package ir.alita.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import ir.alita.app.MainActivity
import ir.alita.app.R
import ir.alita.assistant.AssistantManager
import ir.alita.assistant.AssistantRuntime
import ir.alita.assistant.ListeningPolicy
import ir.alita.core.domain.assistant.AssistantEvent
import ir.alita.core.domain.assistant.AssistantState
import ir.alita.core.domain.assistant.DisabledReason
import ir.alita.core.domain.settings.AssistantSettings
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.engines.EngineRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject

/**
 * Foreground service (type «microphone») that hosts the always-listening loop. It is visible
 * at all times through a persistent notification with Stop / Talk actions, follows the
 * battery-aware listening policy, and releases the microphone whenever listening is paused.
 * It must be started while Alita is visible (UI, notification, tile) as Android 11+ requires.
 */
@AndroidEntryPoint
class AssistantService : Service() {
    @Inject lateinit var runtime: AssistantRuntime
    @Inject lateinit var manager: AssistantManager
    @Inject lateinit var engines: EngineRegistry
    @Inject lateinit var settings: SettingsRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var wakeLock: PowerManager.WakeLock? = null
    private var pauseReason: String? = null
    private var pendingTalk = false

    private val deviceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            scope.launch { evaluate() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                scope.launch {
                    settings.update { it.copy(listeningEnabled = false) }
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_TALK -> pendingTalk = true
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelf(); return START_NOT_STICKY
        }
        val n = notification(AssistantState.Idle.label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) startForeground(Notifications.ID_LISTENING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(Notifications.ID_LISTENING, n)
        running.value = true
        if (!registered) {
            registered = true
            ContextCompat.registerReceiver(this, deviceReceiver, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(Intent.ACTION_BATTERY_LOW); addAction(Intent.ACTION_BATTERY_OKAY); addAction(Intent.ACTION_TIME_TICK)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
            scope.launch {
                engines.reload()
                evaluate()
                manager.state.collect { updateNotification(it) }
            }
            scope.launch { settings.settings.distinctUntilChanged().collect { evaluate() } }
        } else {
            scope.launch { evaluate() }
        }
        return START_STICKY
    }

    private var registered = false

    private suspend fun evaluate() {
        val s = settings.settings.first()
        val decision = ListeningPolicy.decide(s.copy(listeningEnabled = s.listeningEnabled || pendingTalk), device())
        val e = engines.engines()
        when {
            e.stt == null -> {
                pause("مدل تبدیل گفتار به متن نصب نشده است.")
            }
            decision is ListeningPolicy.Decision.Pause && !pendingTalk -> pause(decision.reason)
            else -> {
                pauseReason = null
                if (!runtime.isRunning) runtime.start(scope) { settings.settings.first() }
                manager.refresh(s, micGranted = true, serviceRunning = true)
                if (!e.canListen) manager.dispatch(AssistantEvent.EnginesReady) // push-to-talk still works
                acquireWakeLock(s)
                if (pendingTalk) { pendingTalk = false; runtime.pushToTalk() }
            }
        }
    }

    private fun pause(reason: String) {
        pauseReason = reason
        if (runtime.isRunning) runtime.stop()
        releaseWakeLock()
        manager.dispatch(AssistantEvent.Disable(DisabledReason.USER_DISABLED))
        updateNotification(manager.state.value)
    }

    private fun device(): ListeningPolicy.Device {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val pm = getSystemService(PowerManager::class.java)
        val now = LocalTime.now()
        return ListeningPolicy.Device(plugged, pm.isInteractive, level * 100 / scale, now.hour * 60 + now.minute)
    }

    /**
     * Keeps the CPU awake for audio processing while listening. Acquired with a timeout and
     * renewed by the per-minute policy check, so it can never leak if something goes wrong.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun acquireWakeLock(s: AssistantSettings) {
        val lock = wakeLock ?: getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "alita:listening").apply {
            setReferenceCounted(false)
        }.also { wakeLock = it }
        lock.acquire(WAKE_LOCK_TIMEOUT_MS)
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    private fun notification(status: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, AssistantService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val talk = PendingIntent.getService(this, 2, Intent(this, AssistantService::class.java).setAction(ACTION_TALK), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, Notifications.CHANNEL_LISTENING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (pauseReason == null) "آلیتا گوش‌به‌زنگ است" else "گوش‌به‌زنگی متوقف است")
            .setContentText(pauseReason ?: "$status — پردازش فقط روی گوشی انجام می‌شود")
            .setContentIntent(open)
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(Notification.Action.Builder(null, "توقف", stop).build())
            .addAction(Notification.Action.Builder(null, "صحبت کن", talk).build())
            .addAction(Notification.Action.Builder(null, "تنظیمات", open).build())
            .build()
    }

    private fun updateNotification(state: AssistantState) {
        getSystemService(NotificationManager::class.java).notify(Notifications.ID_LISTENING, notification(state.label))
    }

    override fun onDestroy() {
        runtime.stop()
        releaseWakeLock()
        if (registered) runCatching { unregisterReceiver(deviceReceiver) }
        manager.dispatch(AssistantEvent.Disable(DisabledReason.USER_DISABLED))
        running.value = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "ir.alita.STOP"
        private const val WAKE_LOCK_TIMEOUT_MS = 3 * 60_000L
        const val ACTION_TALK = "ir.alita.TALK"
        private val running = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> get() = running

        fun start(context: Context, talk: Boolean = false) {
            val i = Intent(context, AssistantService::class.java).apply { if (talk) action = ACTION_TALK }
            ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AssistantService::class.java))
        }
    }
}
