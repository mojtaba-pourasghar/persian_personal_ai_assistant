package ir.alita.app.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ir.alita.app.feature.commands.CommandEditorScreen
import ir.alita.app.feature.commands.CommandsScreen
import ir.alita.app.feature.dashboard.DashboardScreen
import ir.alita.app.feature.history.ExecutionHistoryScreen
import ir.alita.app.feature.hub.SettingsHubScreen
import ir.alita.app.feature.learning.LearningCenterScreen
import ir.alita.app.feature.onboarding.OnboardingScreen
import ir.alita.app.feature.security.SecurityScreen
import ir.alita.app.feature.settings.AssistantSettingsScreen
import ir.alita.app.feature.skills.AppSkillsScreen
import ir.alita.app.feature.stats.UsageStatsScreen
import ir.alita.app.feature.voice.VoiceSetupScreen
import ir.alita.app.feature.voice.VoiceTrainingScreen

object Routes {
    const val ONBOARDING = "onboarding"
    const val DASHBOARD = "dashboard"
    const val HUB = "hub"
    const val VOICE_SETUP = "voice_setup"
    const val VOICE_TRAINING = "voice_training"
    const val SETTINGS = "settings"
    const val LEARNING = "learning"
    const val COMMANDS = "commands"
    const val COMMAND_EDITOR = "command_editor?id={id}"
    const val HISTORY = "history"
    const val SKILLS = "skills"
    const val SECURITY = "security"
    const val STATS = "stats"
    const val DEVICE_CHECK = "device_check"
    const val MODELS = "models"

    fun commandEditor(id: Long? = null) = if (id == null) "command_editor" else "command_editor?id=$id"
}

@Composable
fun AlitaNavHost(startWithOnboarding: Boolean, nav: NavHostController = rememberNavController()) {
    val back: () -> Unit = { nav.popBackStack() }
    NavHost(nav, startDestination = if (startWithOnboarding) Routes.ONBOARDING else Routes.DASHBOARD) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(onFinished = {
                nav.navigate(Routes.DASHBOARD) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            })
        }
        composable(Routes.DEVICE_CHECK) {
            OnboardingScreen(onFinished = back, startAtDeviceCheck = true)
        }
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                onOpenHub = { nav.navigate(Routes.HUB) },
                onOpenCommands = { nav.navigate(Routes.COMMANDS) },
                onOpenLearning = { nav.navigate(Routes.LEARNING) },
                onOpenHistory = { nav.navigate(Routes.HISTORY) },
                onOpenVoiceSetup = { nav.navigate(Routes.VOICE_SETUP) },
                onOpenVoiceTraining = { nav.navigate(Routes.VOICE_TRAINING) },
            )
        }
        composable(Routes.HUB) { SettingsHubScreen(onBack = back, onNavigate = { nav.navigate(it) }) }
        composable(Routes.VOICE_SETUP) { VoiceSetupScreen(onBack = back, onOpenModels = { nav.navigate(Routes.MODELS) }) }
        composable(Routes.MODELS) { ir.alita.app.feature.models.ModelsScreen(onBack = back) }
        composable(Routes.VOICE_TRAINING) { VoiceTrainingScreen(onBack = back) }
        composable(Routes.SETTINGS) { AssistantSettingsScreen(onBack = back) }
        composable(Routes.LEARNING) { LearningCenterScreen(onBack = back) }
        composable(Routes.COMMANDS) {
            CommandsScreen(
                onBack = back,
                onNew = { nav.navigate(Routes.commandEditor()) },
                onEdit = { nav.navigate(Routes.commandEditor(it)) },
            )
        }
        composable(
            Routes.COMMAND_EDITOR,
            arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L }),
        ) { CommandEditorScreen(onBack = back) }
        composable(Routes.HISTORY) { ExecutionHistoryScreen(onBack = back) }
        composable(Routes.SKILLS) { AppSkillsScreen(onBack = back) }
        composable(Routes.SECURITY) { SecurityScreen(onBack = back) }
        composable(Routes.STATS) { UsageStatsScreen(onBack = back) }
    }
}
