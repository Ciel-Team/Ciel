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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.inset
import app.ciel.haze.ui.icons.BOUNCE_ROOM
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.settings.AccentStyle
import app.ciel.haze.data.settings.AppSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** The colours offered under Appearance → Accent colour; the first, the welcome's ink blue, is the default. */
val AccentChoices = listOf(
    0xFF2B45D8, 0xFF0A84FF, 0xFF5AC8FA, 0xFF00A3A3, 0xFF30B158, 0xFFA2C617,
    0xFFFFCC00, 0xFFFF9500, 0xFFFA2D48, 0xFFE0408A, 0xFF8E4DE0, 0xFF8E8E93,
).map { it.toInt() }

/** The accent colour the user picked. */
@Composable
fun accentColor(): Color = Color(AppSettings.accentColor.collectAsStateWithLifecycle().value)

/** Dark, base, light, mid: the gradient and mesh are built from the one picked colour. */
private fun paletteOf(base: Color) = listOf(lerp(base, Color.Black, 0.65f), base, lerp(base, Color.White, 0.5f), lerp(base, Color.Black, 0.3f))

/** Fills behind a control with the accent, as Appearance → Accent asks: one colour, a moving gradient or a drifting mesh. */
@Composable
fun Modifier.accent(on: Boolean = true): Modifier {
    val paint = accentPaint()
    val strength by animateFloatAsState(if (on) 1f else 0f, tween(220), label = "accentStrength")
    return drawBehind {
        if (strength != 0f && size.minDimension > 0f) paint(strength, BlendMode.SrcOver)
    }
}

/** Appearance → Tint icons: the accent painted over whatever an icon draws, and only there. */
@Composable
fun Modifier.accentInk(): Modifier {
    val on by AppSettings.tintIcons.collectAsStateWithLifecycle()
    if (!on) return this
    val paint = accentPaint(bright = true)
    // Its own layer, reaching past the icon's box: a bouncing icon draws outside it.
    return drawWithContent {
        val reach = BOUNCE_ROOM.toPx()
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(Offset.Zero, size).inflate(reach), Paint())
            drawContent()
            inset(-reach) { paint(1f, BlendMode.SrcAtop) }
            canvas.restore()
        }
    }
}

/** Draws the accent over an area. [bright] leaves out the darkest shade, which would lose an icon. */
@Composable
private fun accentPaint(bright: Boolean = false): DrawScope.(alpha: Float, blend: BlendMode) -> Unit {
    val style by AppSettings.accentStyle.collectAsStateWithLifecycle()
    val base = accentColor()
    // Icons keep to the picked colour and lighter: a darker shade reads as a dim icon.
    val ink = remember(base, bright) { if (bright) paletteOf(base).let { listOf(base, base, it[2], base) } else paletteOf(base) }
    // Fading to clear black darkens the way there, which the fills want and the icons don't.
    fun clear(color: Color) = if (bright) color.copy(alpha = 0f) else Color.Transparent
    val multiColors by AppSettings.multiAccent.collectAsStateWithLifecycle()
    val multi = remember(multiColors) { multiColors.map(::Color) }
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    // Animated values are read only while drawing: a read during composition recomposed every user each frame.
    val motion = if (reduced || style == AccentStyle.SINGLE || !app.ciel.haze.ui.screens.LocalArtworkMotion.current) null else rememberInfiniteTransition(label = "accent")
    val drift = motion?.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "accentDrift")
    val glow = motion?.animateFloat(0f, 1f, infiniteRepeatable(tween(3400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "accentGlow")
    return { alpha, blend ->
        val t = drift?.value ?: 0.125f
        val g = glow?.value ?: 0.5f
        val angle = t * 2f * PI.toFloat()
        when (style) {
            AccentStyle.SINGLE -> drawRect(base, alpha = alpha, blendMode = blend)
            AccentStyle.GRADIENT -> {
                val start = Offset(size.width * (0.5f + 0.6f * cos(angle)), size.height * (0.5f + 0.9f * sin(angle)))
                val end = Offset(size.width - start.x, size.height - start.y)
                drawRect(Brush.linearGradient(ink + ink[0], start, end, TileMode.Mirror), alpha = alpha, blendMode = blend)
            }
            AccentStyle.MESH -> {
                drawRect(if (bright) base else lerp(base, Color.Black, 0.8f), alpha = alpha, blendMode = blend)
                val reach = max(size.width, size.height)
                listOf(ink[1] to 0f, ink[2] to 2.1f, ink[3] to 4.2f).forEach { (color, phase) ->
                    val center = Offset(
                        size.width * (0.5f + 0.42f * cos(angle + phase)),
                        size.height * (0.5f + 0.5f * sin(angle * 2f + phase)),
                    )
                    drawRect(Brush.radialGradient(listOf(color, clear(color)), center, reach * (0.45f + 0.15f * g)), alpha = alpha, blendMode = blend)
                }
            }
            AccentStyle.MULTI -> {
                // Slides your colours along; the mirrored tile keeps the loop seamless.
                val shift = size.width * 2f * t
                drawRect(
                    Brush.linearGradient(multi, Offset(-shift, 0f), Offset(size.width * 2f - shift, size.height), TileMode.Mirror),
                    alpha = alpha,
                    blendMode = blend,
                )
            }
        }
        if (style != AccentStyle.SINGLE) {
            drawRect(
                Brush.radialGradient(
                    listOf(lerp(base, Color.White, 0.75f).copy(alpha = 0.33f), clear(lerp(base, Color.White, 0.75f))),
                    center = Offset(size.width * (0.15f + 0.7f * g), size.height * 0.25f),
                    radius = max(size.width, size.height) * 0.6f,
                ),
                alpha = alpha,
                blendMode = blend,
            )
        }
    }
}
