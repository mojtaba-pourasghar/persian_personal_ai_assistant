package ir.alita.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ir.alita.core.designsystem.theme.AlitaPalette
import ir.alita.core.designsystem.theme.AlitaTheme
import kotlin.math.PI
import kotlin.math.sin

/* ------------------------------------------------------------------------------------------
 * Visual language of the Canva designs: night-navy screens with a faint violet horizon,
 * glass cards with a thin light edge, violet gradient pill buttons and a glowing glass orb.
 * ---------------------------------------------------------------------------------------- */

object Glass {
    val fill = Brush.verticalGradient(listOf(Color(0xFF1C1F3C).copy(alpha = 0.92f), Color(0xFF141630).copy(alpha = 0.92f)))
    val fillStrong = Brush.verticalGradient(listOf(Color(0xFF23264A), Color(0xFF181A36)))
    val edge = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color(0xFF7C5CFF).copy(alpha = 0.10f)))
    val violetEdge = Brush.horizontalGradient(listOf(AlitaPalette.Violet, AlitaPalette.Aqua.copy(alpha = 0.7f)))
    val button = Brush.horizontalGradient(listOf(Color(0xFF5B3DF5), Color(0xFF7C5CFF), Color(0xFF8C6DFF)))
    val buttonDisabled = Brush.horizontalGradient(listOf(Color(0xFF2C2F52), Color(0xFF2C2F52)))
}

/** Glass surface used by every card in the designs. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(18.dp), strong: Boolean = false, edge: Brush = Glass.edge): Modifier =
    this.clip(shape).background(if (strong) Glass.fillStrong else Glass.fill, shape).border(1.dp, edge, shape)

/**
 * App-wide background: deep night gradient, a soft violet glow behind the content and the
 * glowing horizon dunes and planet rim from the brand imagery.
 */
@Composable
fun AlitaBackdrop(modifier: Modifier = Modifier, horizon: Boolean = true, content: @Composable BoxScope.() -> Unit = {}) {
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                val w = size.width; val h = size.height
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0B0D1E), Color(0xFF0F1230), Color(0xFF0C0E22))))
                // Soft violet bloom in the upper middle.
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFF5B3DF5).copy(alpha = 0.16f), Color.Transparent), Offset(w * 0.5f, h * 0.28f), w * 0.9f),
                    radius = w * 0.9f, center = Offset(w * 0.5f, h * 0.28f),
                )
                if (horizon) {
                    // Planet rim peeking from the top-left corner (RTL: away from the title).
                    val pc = Offset(-w * 0.18f, h * 0.18f); val pr = w * 0.62f
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF16195A).copy(alpha = 0.55f), Color(0xFF0E1030).copy(alpha = 0.2f)), pc, pr), pr, pc)
                    drawCircle(
                        Brush.sweepGradient(listOf(AlitaPalette.Aqua.copy(alpha = 0.0f), AlitaPalette.Aqua.copy(alpha = 0.55f), Color(0xFF3B82F6).copy(alpha = 0.4f), AlitaPalette.Aqua.copy(alpha = 0.0f)), pc),
                        pr, pc, style = Stroke(width = 2.dp.toPx()),
                    )
                    drawCircle(Brush.sweepGradient(listOf(Color.Transparent, AlitaPalette.Aqua.copy(alpha = 0.12f), Color.Transparent), pc), pr + 6.dp.toPx(), pc, style = Stroke(width = 12.dp.toPx()))
                    // Three glowing dunes at the bottom.
                    listOf(0.70f to 0.55f, 0.80f to 0.75f, 0.90f to 0.95f).forEachIndexed { i, (y, a) ->
                        val top = h * y
                        val path = Path().apply {
                            moveTo(0f, top + h * 0.04f)
                            cubicTo(w * 0.25f, top - h * 0.05f, w * 0.55f, top + h * 0.07f, w, top - h * 0.02f * (i + 1))
                            lineTo(w, h); lineTo(0f, h); close()
                        }
                        drawPath(path, Brush.verticalGradient(listOf(Color(0xFF1B1760).copy(alpha = 0.35f * a), Color(0xFF0C0E22).copy(alpha = 0.9f)), top - h * 0.05f, h))
                        val edgePath = Path().apply {
                            moveTo(0f, top + h * 0.04f)
                            cubicTo(w * 0.25f, top - h * 0.05f, w * 0.55f, top + h * 0.07f, w, top - h * 0.02f * (i + 1))
                        }
                        drawPath(edgePath, Color(0xFF6C4DFF).copy(alpha = 0.10f * a), style = Stroke(width = 10.dp.toPx()))
                        drawPath(edgePath, Color(0xFF8C6DFF).copy(alpha = 0.45f * a), style = Stroke(width = 1.2.dp.toPx()))
                    }
                }
            },
        content = content,
    )
}

/** Violet gradient pill button (the main call to action in every design). */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    height: Dp = 54.dp,
) {
    val shape = CircleShape
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                if (enabled) drawRoundRect(
                    Brush.radialGradient(listOf(AlitaPalette.Violet.copy(alpha = 0.35f), Color.Transparent), center, size.width * 0.6f),
                    topLeft = Offset(-12f, 6f), size = Size(size.width + 24f, size.height + 18f), cornerRadius = CornerRadius(size.height),
                )
            }
            .clip(shape)
            .background(if (enabled) Glass.button else Glass.buttonDisabled)
            .border(1.dp, Color.White.copy(alpha = if (enabled) 0.18f else 0.06f), shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(20.dp), tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = if (enabled) 1f else 0.4f))
        }
    }
}

/** Outlined glass pill (secondary action: «تکرار», «ثبت مجدد»). */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = AlitaPalette.InkHigh,
    height: Dp = 54.dp,
    enabled: Boolean = true,
) {
    Box(
        modifier.fillMaxWidth().height(height).glass(CircleShape, strong = true, edge = Brush.horizontalGradient(listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0.25f))))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(20.dp), tint = color)
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = MaterialTheme.typography.titleMedium, color = color.copy(alpha = if (enabled) 1f else 0.4f))
        }
    }
}

/** Square glass icon button (the gear at the top of the dashboard). */
@Composable
fun GlassIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    Box(
        modifier.size(size).glass(RoundedCornerShape(14.dp), strong = true, edge = Brush.verticalGradient(listOf(AlitaPalette.Violet.copy(alpha = 0.7f), AlitaPalette.Violet.copy(alpha = 0.3f))))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription, tint = AlitaPalette.InkHigh, modifier = Modifier.size(22.dp)) }
}

/** Vertical icon card: privacy promises, enrollment tips. */
@Composable
fun IconTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = AlitaPalette.Aqua, badge: ImageVector? = null) {
    Column(
        modifier.glass(RoundedCornerShape(18.dp)).padding(vertical = 18.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Icon(icon, null, tint = tint, modifier = Modifier.size(40.dp))
            if (badge != null) {
                Icon(badge, null, tint = AlitaPalette.Aqua, modifier = Modifier.size(20.dp).align(Alignment.BottomEnd)
                    .background(AlitaPalette.Night, CircleShape))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = AlitaPalette.InkHigh)
    }
}

/** Small round icon well used at the start of list rows (permissions, commands). */
@Composable
fun IconWell(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = AlitaPalette.InkHigh, size: Dp = 44.dp) {
    Box(
        modifier.size(size).glass(RoundedCornerShape(12.dp), strong = true),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.5f)) }
}

/** «اعطا شده» / status pill with a tick. */
@Composable
fun TickPill(text: String, color: Color = AlitaPalette.Aqua, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(CircleShape).background(color.copy(alpha = 0.12f)).border(1.dp, color.copy(alpha = 0.45f), CircleShape)
            .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, null, tint = AlitaPalette.Night, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/** Small violet action pill («اعطا کن»). */
@Composable
fun PillAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(CircleShape).background(Glass.button).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White) }
}

/** Coloured status badge («موفق», «ناموفق», «متوقف‌شده», «کم‌خطر»). */
@Composable
fun StatusBadge(text: String, color: Color, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.14f)).border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(16.dp), tint = color)
            Spacer(Modifier.width(4.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/** Glass chip used for filters and phrase lists; [selected] fills it with the violet gradient. */
@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val shape = CircleShape
    Row(
        modifier.clip(shape)
            .then(if (selected) Modifier.background(Glass.button).border(1.dp, Color.White.copy(alpha = 0.2f), shape) else Modifier.glass(shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(16.dp), tint = if (selected) Color.White else AlitaPalette.InkMedium)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) Color.White else AlitaPalette.InkHigh)
    }
}

/** Enrollment progress: ticked circles joined by a line, current one glowing. */
@Composable
fun StepDots(total: Int, done: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        repeat(total) { i ->
            if (i > 0) Box(Modifier.width(8.dp).height(2.dp).background(if (i <= done) AlitaPalette.Violet else AlitaPalette.NightOutline))
            val isDone = i < done
            val current = i == done
            Box(
                Modifier.size(28.dp)
                    .drawBehind { if (current) drawCircle(Brush.radialGradient(listOf(AlitaPalette.Violet.copy(alpha = 0.6f), Color.Transparent)), size.minDimension) }
                    .clip(CircleShape)
                    .background(if (isDone) AlitaPalette.Violet else Color.Transparent)
                    .border(2.dp, if (isDone || current) AlitaPalette.Violet else AlitaPalette.NightOutline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (isDone) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                else if (current) Box(Modifier.size(12.dp).clip(CircleShape).background(AlitaPalette.Violet.copy(alpha = 0.7f)))
            }
        }
    }
}

/** Segmented meter (voice volume / ambient noise) from the enrollment design. */
@Composable
fun LevelMeter(label: String, icon: ImageVector, level: Float, color: Color, modifier: Modifier = Modifier, segments: Int = 6) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = AlitaPalette.InkHigh)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val lit = (level.coerceIn(0f, 1f) * segments + 0.5f).toInt()
            repeat(segments) { i ->
                Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(if (i < lit) color else AlitaPalette.NightOutline))
            }
        }
    }
}

/** Big glass microphone with live audio bars on both sides (violet left, aqua right). */
@Composable
fun MicOrb(level: Float, active: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val t = rememberInfiniteTransition(label = "mic")
    val phase by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "p")
    Box(modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val bars = 7
            val gap = 9.dp.toPx(); val bw = 4.dp.toPx()
            val cx = center.x; val r = 62.dp.toPx()
            for (side in listOf(-1, 1)) {
                for (i in 0 until bars) {
                    val dist = r + 14.dp.toPx() + i * gap
                    val wave = if (active) (0.35f + 0.65f * level.coerceIn(0f, 1f)) * (0.55f + 0.45f * sin(phase + i * 0.9f + side)) else 0.12f
                    val falloff = 1f - i / (bars + 1f)
                    val hh = (12.dp.toPx() + 70.dp.toPx() * wave * falloff)
                    val col = if (side < 0) AlitaPalette.Violet else AlitaPalette.Aqua
                    drawLine(col.copy(alpha = 0.35f + 0.65f * falloff), Offset(cx + side * dist, center.y - hh / 2), Offset(cx + side * dist, center.y + hh / 2), bw, StrokeCap.Round)
                }
            }
            drawCircle(Brush.radialGradient(listOf(AlitaPalette.Violet.copy(alpha = 0.45f), Color.Transparent), center, r * 1.5f), r * 1.5f, center)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF1F1B5C), Color(0xFF101233)), center, r), r, center)
            drawCircle(Brush.sweepGradient(listOf(AlitaPalette.Violet, AlitaPalette.Aqua, AlitaPalette.Violet), center), r, center, style = Stroke(2.5.dp.toPx()))
            drawCircle(Brush.radialGradient(listOf(Color.Transparent, AlitaPalette.Violet.copy(alpha = 0.35f)), center, r), r * 0.98f, center)
        }
        Box(
            Modifier.size(124.dp).clip(CircleShape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Mic, null, tint = Color(0xFFB9A8FF), modifier = Modifier.size(56.dp)) }
    }
}

/** Phone with lock + no-wifi glyphs, leaning behind the orb (welcome design). */
@Composable
fun PhoneIllustration(modifier: Modifier = Modifier) {
    Box(modifier.size(width = 120.dp, height = 210.dp).rotate(12f)) {
        Box(
            Modifier.fillMaxSize()
                .drawBehind {
                    drawRoundRect(Brush.radialGradient(listOf(AlitaPalette.Aqua.copy(alpha = 0.25f), Color.Transparent), center, size.maxDimension), cornerRadius = CornerRadius(40f))
                }
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF1B1F44), Color(0xFF0D0F26))))
                .border(2.dp, Brush.verticalGradient(listOf(Color(0xFF8FA0FF), Color(0xFF3B3F7A))), RoundedCornerShape(22.dp)),
        )
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Lock, null, tint = AlitaPalette.Aqua, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(14.dp))
            Icon(Icons.Outlined.WifiOff, null, tint = AlitaPalette.Aqua, modifier = Modifier.size(30.dp))
        }
    }
}

/** Thin glass progress bar with the violet→aqua gradient. */
@Composable
fun GlowProgress(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(AlitaPalette.NightOutline)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(Glass.violetEdge))
    }
}

/** Screen title block used by the brand screens: violet «آلیتا» with a caption. */
@Composable
fun BrandHeader(subtitle: String, modifier: Modifier = Modifier, title: String = "آلیتا") {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = Color(0xFF9B7FFF), fontWeight = FontWeight.Black)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
    }
}

/** Breathing glow behind content (used by onboarding hero art). */
@Composable
fun HeroGlow(modifier: Modifier = Modifier, color: Color = AlitaPalette.Violet) {
    val t = rememberInfiniteTransition(label = "glow")
    val a by t.animateFloat(0.25f, 0.45f, infiniteRepeatable(tween(2400), RepeatMode.Reverse), label = "a")
    Canvas(modifier) {
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = a), Color.Transparent), center, size.minDimension / 2), size.minDimension / 2, center)
    }
}
