package ir.alita.engines.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.core.domain.audio.AudioCapture
import ir.alita.core.domain.audio.AudioFormatSpec
import ir.alita.core.domain.audio.AudioFrame
import ir.alita.core.domain.audio.CaptureStatus
import ir.alita.core.domain.settings.AssistantSettings
import ir.alita.core.domain.settings.NoiseEngine
import ir.alita.core.domain.settings.SettingsRepository
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Microphone capture: 16 kHz mono PCM16 from AudioRecord (VOICE_RECOGNITION source) on a
 * dedicated high-priority thread, emitted as 10 ms frames.
 *
 *  • attaches the platform NoiseSuppressor / AcousticEchoCanceler / AGC when available and enabled
 *  • detects being silenced by a phone call or another recorder (Android 10+ concurrent capture)
 *  • restarts on microphone route changes (headset / Bluetooth) and on read errors
 *  • reference counted: the listening service and the enrollment screens can share it
 */
@Singleton
class AndroidAudioCapture @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) : AudioCapture {

    private val _status = MutableStateFlow<CaptureStatus>(CaptureStatus.Stopped)
    override val status: StateFlow<CaptureStatus> = _status

    private val _frames = MutableSharedFlow<AudioFrame>(extraBufferCapacity = 200, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override fun frames(): Flow<AudioFrame> = _frames.asSharedFlow()

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val users = AtomicInteger(0)
    private val running = AtomicBoolean(false)
    private val restartRequested = AtomicBoolean(false)
    private var thread: Thread? = null
    @Volatile private var record: AudioRecord? = null
    private val effects = mutableListOf<AudioEffect>()
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Which platform effects are actually active right now (for the diagnostics UI). */
    val activeEffects = MutableStateFlow<List<String>>(emptyList())

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = requestRestart(added)
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = requestRestart(removed)
        private fun requestRestart(devices: Array<out AudioDeviceInfo>) {
            if (devices.any { it.isSource }) restartRequested.set(true)
        }
    }

    private val recordingCallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                val session = record?.audioSessionId ?: return
                val mine = configs.firstOrNull { it.clientAudioSessionId == session } ?: return
                if (!running.get()) return
                _status.value = if (mine.isClientSilenced) CaptureStatus.Silenced else CaptureStatus.Running
            }
        }
    } else null

    override suspend fun start() {
        if (users.incrementAndGet() > 1 && running.get()) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            users.decrementAndGet()
            _status.value = CaptureStatus.Failed("مجوز میکروفون داده نشده است.")
            return
        }
        val s = settings.settings.first()
        running.set(true)
        audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) audioManager.registerAudioRecordingCallback(recordingCallback!!, mainHandler)
        thread = Thread({ loop(s) }, "alita-mic").apply { start() }
    }

    override suspend fun stop() {
        if (users.decrementAndGet() > 0) return
        users.set(0)
        running.set(false)
        thread?.join(1000)
        thread = null
        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) runCatching { audioManager.unregisterAudioRecordingCallback(recordingCallback!!) }
        _status.value = CaptureStatus.Stopped
    }

    @SuppressLint("MissingPermission")
    private fun open(s: AssistantSettings): AudioRecord {
        val min = AudioRecord.getMinBufferSize(AudioFormatSpec.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, AudioFormatSpec.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, AudioFormatSpec.SAMPLE_RATE / 5 * 2),
        )
        check(r.state == AudioRecord.STATE_INITIALIZED) { "میکروفون در دسترس نیست." }
        attachEffects(r.audioSessionId, s)
        return r
    }

    private fun attachEffects(session: Int, s: AssistantSettings) {
        releaseEffects()
        val names = mutableListOf<String>()
        if (s.noiseSuppression && s.noiseEngine == NoiseEngine.HARDWARE && NoiseSuppressor.isAvailable()) {
            NoiseSuppressor.create(session)?.let { it.enabled = true; effects += it; names += "حذف نویز سخت‌افزاری" }
        }
        if (s.echoCancellation && AcousticEchoCanceler.isAvailable()) {
            AcousticEchoCanceler.create(session)?.let { it.enabled = true; effects += it; names += "حذف اکو سخت‌افزاری" }
        }
        if (s.autoGain && AutomaticGainControl.isAvailable()) {
            AutomaticGainControl.create(session)?.let { it.enabled = true; effects += it; names += "تقویت خودکار سخت‌افزاری" }
        }
        activeEffects.value = names
    }

    private fun releaseEffects() {
        effects.forEach { runCatching { it.release() } }
        effects.clear()
    }

    private fun inCall(): Boolean = audioManager.mode == AudioManager.MODE_IN_CALL || audioManager.mode == AudioManager.MODE_IN_COMMUNICATION

    private fun loop(s: AssistantSettings) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        var failures = 0
        while (running.get()) {
            val r = try {
                open(s)
            } catch (e: Exception) {
                _status.value = CaptureStatus.Failed(e.message ?: "خطای میکروفون")
                if (++failures > 5) break
                Thread.sleep(1000L * failures)
                continue
            }
            record = r
            restartRequested.set(false)
            try {
                r.startRecording()
                _status.value = CaptureStatus.Running
                val buf = ShortArray(AudioFormatSpec.FRAME_SAMPLES)
                var frames = 0
                while (running.get() && !restartRequested.get()) {
                    val n = r.read(buf, 0, buf.size)
                    if (n < 0) throw IllegalStateException("read error $n")
                    if (n == 0) continue
                    if (++frames % 50 == 0) {
                        // Phone call / VoIP: never compete with the call for the microphone.
                        if (inCall()) _status.value = CaptureStatus.Silenced
                        else if (_status.value == CaptureStatus.Silenced && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) _status.value = CaptureStatus.Running
                    }
                    _frames.tryEmit(AudioFrame(buf.copyOf(n), System.nanoTime()))
                }
                failures = 0
            } catch (e: Exception) {
                _status.value = CaptureStatus.Failed(e.message ?: "خطای میکروفون")
                Thread.sleep(500)
            } finally {
                runCatching { r.stop() }
                releaseEffects()
                r.release()
                record = null
            }
        }
        _status.value = CaptureStatus.Stopped
    }
}
