package ir.alita.app.service

import android.app.Activity
import android.os.Bundle
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import ir.alita.core.security.DeviceAuthGate
import ir.alita.core.security.DeviceAuthResult
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Transparent host for BiometricPrompt and system consent dialogs. */
@AndroidEntryPoint
class ConsentActivity : FragmentActivity() {
    @Inject lateinit var coordinator: ConsentCoordinator
    @Inject lateinit var auth: DeviceAuthGate
    private var requestId = -1

    private val senderLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        finishWith(r.resultCode == Activity.RESULT_OK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestId = intent.getIntExtra(EXTRA_ID, -1)
        if (savedInstanceState != null) return
        when (val req = coordinator.request(requestId)) {
            is ConsentCoordinator.Request.DeviceAuth -> lifecycleScope.launch {
                val r = auth.authenticate(this@ConsentActivity, req.title, req.description)
                // No screen lock → sensitive actions are refused (voice alone is never enough).
                finishWith(r == DeviceAuthResult.Success)
            }
            is ConsentCoordinator.Request.Sender -> senderLauncher.launch(IntentSenderRequest.Builder(req.sender).build())
            null -> finish()
        }
    }

    private fun finishWith(ok: Boolean) {
        coordinator.complete(requestId, ok)
        finish()
    }

    companion object {
        const val EXTRA_ID = "consent_id"
    }
}
