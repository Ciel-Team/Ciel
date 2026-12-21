package app.ciel.haze.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.settings.AccentStyle
import app.ciel.haze.data.settings.AppSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** The onboarding clip's ink: its mid blue is the single accent colour. */
val InkAccent = Color(0xFF2B45D8)
private val INK = listOf(Color(0xFF0B1660), Color(0xFF2B45D8), Color(0xFF8DA2F2), Color(0xFF1A2A9C), Color(0xFF0B1660))
private val INK_DEEP = Color(0xFF070D3A)

/** Fills behind a control with the accent, as Appearance → Accent asks: one colour, a moving gradient or a drifting mesh. */
@Composable
fun Modifier.accent(on: Boolean = true): Modifier {
    val style by AppSettings.accentStyle.collectAsStateWithLifecycle()
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val strength by animateFloatAsState(if (on) 1f else 0f, tween(220), label = "accentStrength")
    val motion = rememberInfiniteTransition(label = "accent")
    val drift by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "accentDrift")
    val glow by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(3400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "accentGlow")
    val t = if (reduced) 0.125f else drift
    val g = if (reduced) 0.5f else glow
    return drawBehind {
        if (strength == 0f || size.minDimension <= 0f) return@drawBehind
        val angle = t * 2f * PI.toFloat()
        when (style) {
            AccentStyle.SINGLE -> drawRect(InkAccent, alpha = strength)
            AccentStyle.GRADIENT -> {
                val start = Offset(size.width * (0.5f + 0.6f * cos(angle)), size.height * (0.5f + 0.9f * sin(angle)))
                val end = Offset(size.width - start.x, size.height - start.y)
                drawRect(Brush.linearGradient(INK, start, end, TileMode.Mirror), alpha = strength)
            }
            AccentStyle.MESH -> {
                drawRect(INK_DEEP, alpha = strength)
                val reach = max(size.width, size.height)
                listOf(INK[1] to 0f, INK[2] to 2.1f, INK[3] to 4.2f).forEach { (color, phase) ->
                    val center = Offset(
                        size.width * (0.5f + 0.42f * cos(angle + phase)),
                        size.height * (0.5f + 0.5f * sin(angle * 2f + phase)),
                    )
                    drawRect(Brush.radialGradient(listOf(color, Color.Transparent), center, reach * (0.45f + 0.15f * g)), alpha = strength)
                }
            }
        }
        if (style != AccentStyle.SINGLE) {
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0x55C9D4FF), Color.Transparent),
                    center = Offset(size.width * (0.15f + 0.7f * g), size.height * 0.25f),
                    radius = max(size.width, size.height) * 0.6f,
                ),
                alpha = strength,
            )
        }
    }
}
