package ir.alita.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import ir.alita.app.navigation.AlitaNavHost
import ir.alita.core.designsystem.theme.AlitaTheme

/** FragmentActivity (not ComponentActivity) because BiometricPrompt requires it. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Tile / boot notification: start listening while the activity is visible (Android 11+ rule). */
    private fun handleIntent(intent: android.content.Intent?) {
        if (intent?.action == ACTION_START_LISTENING) {
            ir.alita.app.service.AssistantService.start(this)
        }
    }

    companion object {
        const val ACTION_START_LISTENING = "ir.alita.START_LISTENING"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        enableEdgeToEdge()
        setContent {
            AlitaTheme {
                val vm: MainViewModel = hiltViewModel()
                val onboardingDone by vm.onboardingCompleted.collectAsStateWithLifecycle()
                // Surface provides the correct content colour (onBackground) to every screen.
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // Wait for the persisted value before choosing the start destination.
                    onboardingDone?.let { AlitaNavHost(startWithOnboarding = !it) }
                }
            }
        }
    }
}
