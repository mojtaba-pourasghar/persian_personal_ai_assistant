package ir.alita.app.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ir.alita.app.util.fa
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.alita.core.designsystem.component.PrivacyFooter
import ir.alita.core.designsystem.component.StatusChip
import ir.alita.core.designsystem.component.VoiceOrb
import ir.alita.core.designsystem.theme.AlitaPalette
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.core.domain.assistant.AssistantState

@Composable
fun DashboardScreen(
    onOpenHub: () -> Unit,
    onOpenCommands: () -> Unit,
    onOpenLearning: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVoiceSetup: () -> Unit,
    onOpenVoiceTraining: () -> Unit,
    vm: DashboardViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val level by vm.audioLevel.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header
        Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("آلیتا", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.align(Alignment.Center))
            IconButton(
                onClick = onOpenHub,
                modifier = Modifier.align(Alignment.CenterStart)
                    .border(1.dp, AlitaTheme.colors.cardBorder, MaterialTheme.shapes.small),
            ) { Icon(Icons.Outlined.Settings, contentDescription = "تنظیمات") }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val listening = ui.serviceRunning && ui.state !is AssistantState.Disabled
            StatusChip(
                text = if (listening) "گوش‌به‌زنگ فعال" else "گوش‌به‌زنگی غیرفعال",
                dotColor = if (listening) AlitaTheme.colors.success else AlitaTheme.colors.textSecondary,
                modifier = Modifier.clickable { vm.setListening(!ui.serviceRunning) },
            )
            StatusChip(text = "آفلاین", icon = Icons.Outlined.CloudOff)
        }

        // Orb + real state
        VoiceOrb(ui.state, Modifier.size(260.dp).padding(top = 8.dp), audioLevel = level)
        Text(ui.state.label, style = MaterialTheme.typography.headlineSmall)
        val detail = when (val s = ui.state) {
            is AssistantState.Disabled -> s.reason.message
            is AssistantState.Listening -> s.partialText
            is AssistantState.Executing -> s.stepLabel
            is AssistantState.Error -> s.message
            is AssistantState.NeedsConfirmation -> s.prompt
            else -> ""
        }
        if (detail.isNotEmpty()) {
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = AlitaTheme.colors.textSecondary, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(16.dp))

        if (ui.setup.any { !it.done }) {
            SetupCard(ui.setup, onAction = { a ->
                when (a) {
                    SetupAction.VOICE_SETUP -> onOpenVoiceSetup()
                    SetupAction.VOICE_TRAINING -> onOpenVoiceTraining()
                    SetupAction.RETRY -> vm.retrySetup()
                }
            })
            Spacer(Modifier.height(12.dp))
        }

        // Transcript (from the real conversation history)
        if (ui.lastUser == null && ui.lastAssistant == null) {
            Text(
                "هنوز گفت‌وگویی ثبت نشده است.",
                style = MaterialTheme.typography.bodySmall,
                color = AlitaTheme.colors.textSecondary,
            )
        } else {
            ui.lastUser?.let { Bubble("آخرین جمله شما", it.text, user = true) }
            Spacer(Modifier.height(8.dp))
            ui.lastAssistant?.let { Bubble("پاسخ آلیتا", it.text, user = false) }
        }
        Spacer(Modifier.height(20.dp))

        // Actions row: as in the design, mic in the middle
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuickAction(Icons.AutoMirrored.Outlined.List, "فرمان‌های من", onOpenCommands)
            QuickAction(Icons.Outlined.School, "مرکز یادگیری", onOpenLearning)
            MicButton(onClick = { if (!vm.talk()) vm.sayNotReady() })
            QuickAction(Icons.Outlined.History, "تاریخچه", onOpenHistory)
        }
        Spacer(Modifier.height(16.dp))
        PrivacyFooter()
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Bubble(caption: String, text: String, user: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (user) Avatar(Icons.Outlined.Person)
        Spacer(Modifier.width(8.dp))
        Column(
            Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, AlitaTheme.colors.cardBorder, MaterialTheme.shapes.medium)
                .padding(12.dp),
        ) {
            Text(
                caption, style = MaterialTheme.typography.labelSmall,
                color = if (user) AlitaTheme.colors.textSecondary else AlitaTheme.colors.accent,
            )
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.width(8.dp))
        if (!user) Avatar(Icons.Outlined.Mic)
    }
}

@Composable
private fun Avatar(icon: ImageVector) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = AlitaTheme.colors.textSecondary) }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .size(width = 80.dp, height = 76.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, AlitaTheme.colors.cardBorder, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MicButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(88.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(AlitaPalette.Violet, AlitaPalette.VioletDeep)))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.Mic, contentDescription = "صحبت کن", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(36.dp)) }
}

@Composable
private fun SetupCard(steps: List<SetupStep>, onAction: (SetupAction) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, SetupBorder(), MaterialTheme.shapes.medium).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("مراحل آماده‌سازی", style = MaterialTheme.typography.titleMedium)
        steps.forEach { st ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (st.done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null,
                        tint = if (st.done) AlitaTheme.colors.success else AlitaTheme.colors.textSecondary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(st.title, style = MaterialTheme.typography.titleSmall)
                        Text(st.detail, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
                    }
                    st.action?.let { act -> TextButton(onClick = { onAction(act) }) { Text(st.actionLabel) } }
                }
                st.progress?.let { f ->
                    androidx.compose.material3.LinearProgressIndicator(progress = { f }, modifier = Modifier.fillMaxWidth())
                    Text("${(f * 100).toInt().fa()}٪", style = MaterialTheme.typography.labelSmall, color = AlitaTheme.colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun SetupBorder() = AlitaTheme.colors.cardBorder
