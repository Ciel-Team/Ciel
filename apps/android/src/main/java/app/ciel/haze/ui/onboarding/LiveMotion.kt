package app.ciel.haze.ui.onboarding

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.settings.AppSettings

/**
 * The live backgrounds behind onboarding and the Replay cards. To swap one in, add it here
 * and point [DefaultLiveMotion] at it; every caller follows.
 */
enum class LiveMotion { SINE_GLOW, INK_VIDEO }

val DefaultLiveMotion = LiveMotion.SINE_GLOW

@Composable
fun LiveMotionBackground(
    modifier: Modifier = Modifier,
    motion: LiveMotion = DefaultLiveMotion,
    fallbackColor: Color = Color(0xFF02040A),
    onFailure: () -> Unit = {},
) {
    when {
        motion == LiveMotion.SINE_GLOW && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            SineGlow(modifier.background(Color.Black))
        // Shaders need Android 13; older phones keep the ink video.
        else -> CielBackgroundVideo(modifier = modifier, fallbackColor = fallbackColor, onFailure = onFailure)
    }
}

/** Ported from "GLSL Sample027" by Yuki (codepen.io/yukiloz7/pen/yLgYpWM): three glowing sine lines, split by colour. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun SineGlow(modifier: Modifier) {
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val shader = remember { RuntimeShader(SINE_GLOW) }
    val brush = remember(shader) { ShaderBrush(shader) }
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reduced) {
        if (reduced) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                // The pen adds 0.01 a frame at 60 fps.
                time.floatValue += (now - last) / 1e9f * 0.6f
                last = now
            }
        }
    }
    Box(
        modifier.fillMaxSize().drawBehind {
            shader.setFloatUniform("resolution", size.width, size.height)
            shader.setFloatUniform("time", time.floatValue)
            drawRect(brush)
        },
    )
}

private const val SINE_GLOW = """
uniform float2 resolution;
uniform float time;
const float xScale = 1.0;
const float yScale = 0.5;
const float distortion = 0.05;

half4 main(float2 fragCoord) {
    float2 p = (fragCoord * 2.0 - resolution) / min(resolution.x, resolution.y);
    float d = length(p) * distortion;
    float rx = p.x * (1.0 + d);
    float gx = p.x;
    float bx = p.x * (1.0 - d);
    float r = 0.05 / abs(p.y + sin((rx + time) * xScale) * yScale);
    float g = 0.05 / abs(p.y + sin((gx + time) * xScale) * yScale);
    float b = 0.05 / abs(p.y + sin((bx + time) * xScale) * yScale);
    return half4(half3(clamp(float3(r, g, b), 0.0, 1.0)), 1.0);
}
"""
