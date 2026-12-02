package ir.alita.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import ir.alita.core.designsystem.theme.AlitaPalette
import ir.alita.core.domain.assistant.AssistantState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Central voice orb. Every visual property is derived from the real [state] and the real
 * microphone [audioLevel] (0..1). When disabled the orb is static: no fake activity.
 */
@Composable
fun VoiceOrb(
    state: AssistantState,
    modifier: Modifier = Modifier,
    audioLevel: Float = 0f,
) {
    val visual = OrbVisual.of(state)
    val primary by animateColorAsState(visual.primary, tween(500), label = "orbPrimary")
    val secondary by animateColorAsState(visual.secondary, tween(500), label = "orbSecondary")
    val level by animateFloatAsState(audioLevel.coerceIn(0f, 1f), tween(80), label = "level")

    val transition = rememberInfiniteTransition(label = "orb")
    val phase by transition.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(visual.periodMs, easing = LinearEasing)), label = "phase",
    )
    val breath by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(visual.periodMs / 2), RepeatMode.Reverse), label = "breath",
    )
    val animated = visual.animated
    val p = if (animated) phase else 0f
    val b = if (animated) breath else 0.5f

    Canvas(modifier) {
        val radius = size.minDimension / 2f * 0.78f
        val c = center

        // Outer glow (breathes with the state, grows with the voice level)
        drawCircle(
            Brush.radialGradient(
                listOf(primary.copy(alpha = 0.42f + 0.18f * b + 0.2f * level), secondary.copy(alpha = 0.10f), Color.Transparent),
                center = c, radius = radius * 1.32f,
            ),
            radius = radius * 1.32f, center = c,
        )
        // Glass sphere: dark core, coloured inner rim.
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF1A1F6E), Color(0xFF2A2496), primary.copy(alpha = 0.9f)),
                center = Offset(c.x, c.y + radius * 0.1f), radius = radius * 1.02f,
            ),
            radius = radius, center = c,
        )
        drawCircle(
            Brush.radialGradient(listOf(Color.Transparent, secondary.copy(alpha = 0.22f)), center = Offset(c.x, c.y - radius * 0.3f), radius = radius),
            radius = radius, center = c,
        )
        // Rim light: violet → aqua sweep, plus a soft halo.
        drawCircle(
            Brush.sweepGradient(listOf(primary, secondary, Color.White.copy(alpha = 0.9f), primary, secondary.copy(alpha = 0.8f), primary), c),
            radius = radius, center = c, style = Stroke(width = radius * 0.03f),
        )
        drawCircle(primary.copy(alpha = 0.25f), radius = radius * 1.04f, center = c, style = Stroke(width = radius * 0.06f))
        // Specular highlight (top-left) and a reflection on the floor below.
        drawOval(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent), center = Offset(c.x - radius * 0.35f, c.y - radius * 0.55f), radius = radius * 0.3f),
            topLeft = Offset(c.x - radius * 0.65f, c.y - radius * 0.75f), size = Size(radius * 0.6f, radius * 0.4f),
        )
        drawOval(
            Brush.radialGradient(listOf(secondary.copy(alpha = 0.35f), Color.Transparent), center = Offset(c.x, c.y + radius * 1.12f), radius = radius * 0.8f),
            topLeft = Offset(c.x - radius * 0.8f, c.y + radius * 1.02f), size = Size(radius * 1.6f, radius * 0.2f),
        )

        when (visual.kind) {
            OrbKind.WAVES -> drawWaves(c, radius, p, amplitude = visual.baseAmplitude + level * 0.5f, primary, secondary)
            OrbKind.PULSE -> {
                drawWaves(c, radius, p, visual.baseAmplitude, primary, secondary)
                drawCircle(Color.White.copy(alpha = 0.25f + 0.5f * b), radius * (0.18f + 0.1f * b), c)
            }
            OrbKind.RINGS -> repeat(5) { i ->
                val r = radius * (0.15f + 0.16f * i + 0.04f * b)
                drawCircle(secondary.copy(alpha = 0.9f - i * 0.15f), r, c, style = Stroke(radius * 0.025f))
            }
            OrbKind.PARTICLES -> repeat(14) { i ->
                val a = p + i * (2 * PI / 14).toFloat()
                val rr = radius * (0.35f + 0.25f * ((i % 3) / 2f))
                drawCircle(secondary.copy(alpha = 0.8f), radius * 0.03f, Offset(c.x + rr * cos(a), c.y + rr * sin(a)))
                drawCircle(Color.White.copy(alpha = 0.7f), radius * 0.07f, c)
            }
            OrbKind.PROGRESS -> {
                val fraction = (state as? AssistantState.Executing)?.let { it.stepIndex.toFloat() / it.stepCount.coerceAtLeast(1) } ?: 0f
                drawArc(
                    secondary, -90f, 360f * fraction, useCenter = false,
                    topLeft = Offset(c.x - radius * 1.12f, c.y - radius * 1.12f),
                    size = Size(radius * 2.24f, radius * 2.24f),
                    style = Stroke(radius * 0.06f, cap = StrokeCap.Round),
                )
                drawWaves(c, radius, p, visual.baseAmplitude, primary, secondary)
            }
            OrbKind.SPEAKING -> {
                repeat(3) { i ->
                    val k = ((p / (2 * PI).toFloat()) + i / 3f) % 1f
                    drawCircle(secondary.copy(alpha = (1f - k) * 0.6f), radius * (1f + k * 0.3f), c, style = Stroke(radius * 0.02f))
                }
                drawWaves(c, radius, p, visual.baseAmplitude + level * 0.4f, primary, secondary)
            }
            OrbKind.STATIC -> drawWaves(c, radius, 0f, visual.baseAmplitude, primary, secondary)
        }
    }
}

private fun DrawScope.drawWaves(c: Offset, radius: Float, phase: Float, amplitude: Float, primary: Color, secondary: Color) {
    val width = radius * 1.8f
    val start = c.x - width / 2
    val brush = Brush.horizontalGradient(listOf(primary, secondary, Color.White, secondary, primary), startX = start, endX = start + width)
    fun wave(layer: Int, scale: Float): Path {
        val path = Path()
        val steps = 72
        for (s in 0..steps) {
            val t = s / steps.toFloat()
            val x = start + width * t
            val envelope = sin(PI * t).toFloat()
            val y = c.y + sin(t * 3.2f * PI.toFloat() + phase + layer * 1.1f) * radius * 0.42f * amplitude * scale * envelope
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        return path
    }
    // Translucent ribbon between two waves, like the designs' flowing light band.
    val upper = wave(0, 1f); val lower = wave(2, -0.6f)
    val band = Path().apply {
        addPath(upper)
        val steps = 72
        for (s in steps downTo 0) {
            val t = s / steps.toFloat()
            val envelope = sin(PI * t).toFloat()
            lineTo(start + width * t, c.y + sin(t * 3.2f * PI.toFloat() + phase + 2.2f) * radius * 0.42f * amplitude * -0.6f * envelope)
        }
        close()
    }
    drawPath(band, brush, alpha = 0.38f)
    repeat(3) { layer ->
        val path = wave(layer, 1f - layer * 0.35f)
        drawPath(path, brush, alpha = 0.18f, style = Stroke(width = radius * 0.12f, cap = StrokeCap.Round))
        drawPath(path, brush, alpha = 0.95f - layer * 0.25f, style = Stroke(width = radius * (0.045f - layer * 0.01f), cap = StrokeCap.Round))
    }
}

private enum class OrbKind { WAVES, PULSE, RINGS, PARTICLES, PROGRESS, SPEAKING, STATIC }

private data class OrbVisual(
    val primary: Color,
    val secondary: Color,
    val kind: OrbKind,
    val periodMs: Int,
    val baseAmplitude: Float,
    val animated: Boolean = true,
) {
    companion object {
        fun of(state: AssistantState): OrbVisual = when (state) {
            is AssistantState.Disabled -> OrbVisual(Color(0xFF4A4E6E), Color(0xFF6B6F92), OrbKind.STATIC, 4000, 0.25f, animated = false)
            AssistantState.Idle -> OrbVisual(AlitaPalette.Violet, AlitaPalette.Aqua, OrbKind.WAVES, 6000, 0.62f)
            AssistantState.WakeDetected -> OrbVisual(AlitaPalette.Violet, Color.White, OrbKind.PULSE, 900, 0.5f)
            AssistantState.VerifyingSpeaker -> OrbVisual(AlitaPalette.Aqua, AlitaPalette.Aqua, OrbKind.RINGS, 1400, 0.3f)
            is AssistantState.Listening -> OrbVisual(Color(0xFF3B82F6), AlitaPalette.Aqua, OrbKind.WAVES, 1600, 0.4f)
            is AssistantState.Processing -> OrbVisual(AlitaPalette.VioletDeep, AlitaPalette.Aqua, OrbKind.PARTICLES, 2400, 0.2f)
            is AssistantState.NeedsConfirmation -> OrbVisual(AlitaPalette.Amber, AlitaPalette.Violet, OrbKind.PULSE, 1800, 0.3f)
            is AssistantState.Executing -> OrbVisual(AlitaPalette.Violet, AlitaPalette.Aqua, OrbKind.PROGRESS, 2000, 0.3f)
            is AssistantState.Speaking -> OrbVisual(AlitaPalette.Aqua, AlitaPalette.Violet, OrbKind.SPEAKING, 1800, 0.35f)
            is AssistantState.Error -> OrbVisual(AlitaPalette.Coral, Color(0xFFFF9AAE), OrbKind.STATIC, 4000, 0.3f, animated = false)
        }
    }
}
