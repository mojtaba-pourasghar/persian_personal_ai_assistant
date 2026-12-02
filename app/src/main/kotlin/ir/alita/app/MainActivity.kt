package ir.alita.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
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
import ir.alita.core.designsystem.component.AlitaBackdrop
import ir.alita.core.designsystem.theme.AlitaTheme
import androidx.compose.ui.graphics.Color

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
        // Light status/navigation icons on the always-dark brand background.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            AlitaTheme {
                val vm: MainViewModel = hiltViewModel()
                val onboardingDone by vm.onboardingCompleted.collectAsStateWithLifecycle()
                // One shared night backdrop behind every screen, as in the designs. The Surface
                // provides the correct content colour (onBackground) to every screen.
                AlitaBackdrop {
                    Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
                        // Wait for the persisted value before choosing the start destination.
                        onboardingDone?.let { AlitaNavHost(startWithOnboarding = !it) }
                    }
                }
            }
        }
    }
}
