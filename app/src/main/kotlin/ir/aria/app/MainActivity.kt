package ir.aria.app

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
import ir.aria.app.navigation.AriaNavHost
import ir.aria.core.designsystem.theme.AriaTheme

/** FragmentActivity (not ComponentActivity) because BiometricPrompt requires it. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AriaTheme {
                val vm: MainViewModel = hiltViewModel()
                val onboardingDone by vm.onboardingCompleted.collectAsStateWithLifecycle()
                // Surface provides the correct content colour (onBackground) to every screen.
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // Wait for the persisted value before choosing the start destination.
                    onboardingDone?.let { AriaNavHost(startWithOnboarding = !it) }
                }
            }
        }
    }
}
