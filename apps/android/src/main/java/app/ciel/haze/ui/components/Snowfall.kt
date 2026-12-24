package app.ciel.haze.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.Christmas
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.ui.screens.LocalArtworkMotion
import kotlin.math.sin

private const val FLAKES = 60

/** One flake: its place as a share of the screen, and its size in dp. */
data class Snowflake(val x: Float, val y: Float, val radius: Float)

fun snowflake(index: Int, seconds: Float): Snowflake {
    // Irrational steps spread the flakes evenly without a random source to keep.
    val across = (index * 0.618034f) % 1f
    val start = (index * 0.754878f) % 1f
    val size = (index * 0.569840f) % 1f
    val drift = 0.02f * sin(seconds * 0.8f + index)
    return Snowflake(
        x = (across + drift).mod(1f),
        y = (start + seconds * (0.03f + 0.04f * size)).mod(1f),
        radius = 1.2f + 2f * size,
    )
}

/** A light fall of snow over a screen. It only draws, so touches go to what is under it. */
@Composable
fun Snowfall(modifier: Modifier = Modifier) {
    val wanted by AppSettings.snow.collectAsStateWithLifecycle()
    val still by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    if (!wanted || still || !Christmas.isOn()) return
    val moving = LocalArtworkMotion.current
    var seconds by remember { mutableFloatStateOf(0f) }
    // Holds still once the screen has been left alone, like the app's other moving art.
    if (moving) {
        LaunchedEffect(Unit) {
            var last = withFrameNanos { it }
            while (true) {
                withFrameNanos { now ->
                    seconds += (now - last) / 1e9f
                    last = now
                }
            }
        }
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val color = if (dark) Color.White.copy(alpha = 0.55f) else Color(0xFF8FB4DC).copy(alpha = 0.7f)
    Canvas(modifier.fillMaxSize()) {
        repeat(FLAKES) { index ->
            val flake = snowflake(index, seconds)
            drawCircle(color, flake.radius.dp.toPx(), Offset(flake.x * size.width, flake.y * size.height))
        }
    }
}
