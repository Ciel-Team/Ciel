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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.LiveMotion
import app.ciel.haze.ui.theme.accentColor

/**
 * The live background behind onboarding and the Replay cards, as picked under
 * Appearance → Live background. A new one is a [LiveMotion] entry, a shader below
 * and a label in the picker.
 */
@Composable
fun LiveMotionBackground(
    modifier: Modifier = Modifier,
    fallbackColor: Color = Color(0xFF02040A),
    onFailure: () -> Unit = {},
) {
    val motion by AppSettings.liveMotion.collectAsStateWithLifecycle()
    val on by AppSettings.liveMotionOn.collectAsStateWithLifecycle()
    val still by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val shaderReady = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    when {
        motion == LiveMotion.RIBBON_GLOW && shaderReady -> {
            // The ribbon's violet half takes the accent once the user picks their own colour.
            val accent by AppSettings.accentColor.collectAsStateWithLifecycle()
            val tint = if (accent == AppSettings.DEFAULT_ACCENT) RIBBON_VIOLET else Color(accent)
            ShaderMotion(modifier, RIBBON_GLOW, rate = 1f) { shader ->
                shader.setFloatUniform("C2", tint.red, tint.green, tint.blue)
            }
        }
        motion == LiveMotion.COBALT_LOUVRE && shaderReady -> {
            val glow = accentColor()
            ShaderMotion(modifier, COBALT_LOUVRE, rate = -0.99f) { shader ->
                shader.setFloatUniform("glow", glow.red, glow.green, glow.blue)
            }
        }
        motion == LiveMotion.SINE_GLOW && shaderReady -> ShaderMotion(modifier, SINE_GLOW, rate = 0.6f)
        motion == LiveMotion.SCANLINE_RIBBONS && shaderReady -> {
            // Built once per size; a plain holder, so filling it doesn't redraw.
            val field = remember { arrayOfNulls<Pair<Size, android.graphics.BitmapShader>>(1) }
            ShaderMotion(modifier, ScanlineRibbons.SOURCE, rate = ScanlineRibbons.RATE) { shader ->
                val made = field[0]?.takeIf { it.first == size }
                    ?: (size to ScanlineRibbons.field(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))).also { field[0] = it }
                shader.setInputBuffer("field", made.second)
            }
        }
        // Shaders need Android 13; older phones keep the ink video.
        !on || still -> Box(modifier.fillMaxSize().background(fallbackColor))
        else -> CielBackgroundVideo(modifier = modifier, fallbackColor = fallbackColor, onFailure = onFailure)
    }
}

private val RIBBON_VIOLET = Color(0xFF7B61FF)

/** Runs [source] full size; its `time` uniform advances [rate] a second and stops under Reduce motion. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun ShaderMotion(
    modifier: Modifier,
    source: String,
    rate: Float,
    extra: DrawScope.(RuntimeShader) -> Unit = {},
) {
    val reducedMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val on by AppSettings.liveMotionOn.collectAsStateWithLifecycle()
    val reduced = reducedMotion || !on
    val shader = remember(source) { RuntimeShader(source) }
    val brush = remember(shader) { ShaderBrush(shader) }
    val time = remember(source) { mutableFloatStateOf(0f) }
    LaunchedEffect(reduced, source) {
        if (reduced) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                // Elapsed time, not frames, so 120 Hz screens don't run double speed.
                time.floatValue += minOf((now - last) / 1e9f, 0.1f) * rate
                last = now
            }
        }
    }
    Box(
        modifier.background(Color.Black).fillMaxSize().drawBehind {
            shader.setFloatUniform("resolution", size.width, size.height)
            shader.setFloatUniform("time", time.floatValue)
            extra(shader)
            drawRect(brush)
        },
    )
}

/**
 * Ribbon Glow (Originkit), "Glacier": 84 folded layers of cyan-to-violet light.
 * Dropped: the pointer swirl, the half-resolution pass and the dither.
 */
// shortcut: runs at full resolution, one per visible card; render to a half-size layer if cards stutter.
private const val RIBBON_GLOW = """
uniform float2 resolution;
uniform float time;
const float GAIN = 0.62;
const float2 CENTRE = float2(-0.62, 0.24);
const float TILT = 0.6;
const float ZOOM = 1.05;
const float THETA = 2.13;
const float SHEAR = 0.963;
const float SHRINK = 0.953;
const float2 WARP_FREQ = float2(0.42, 2.4);
const float2 WARP_AMP = float2(0.13, 0.027);
const float2 ASPECT = float2(2.1, 0.17);
const float OFFSET = 0.36;
const float GLOW = 0.0021;
const float SOFT = 0.0019;
const float FALLOFF = 0.37;
const float PHASE = 12.0;
const float CYCLE = 0.16;
const float HUE_TRAVEL = 2.0;
const float ANGLE = -3.14159265;
const float3 C1 = float3(0.1843, 0.8275, 0.9490);
uniform float3 C2;
const float3 BG = float3(0.0431, 0.0392, 0.0627);

float2x2 rot(float a) { float c = cos(a); float s = sin(a); return float2x2(c, s, -s, c); }

half4 main(float2 fragCoord) {
    float2 R = resolution;
    float2 pos = (float2(fragCoord.x, R.y - fragCoord.y) - 0.5 * R) / R.y;
    pos = rot(ANGLE) * pos;
    float t = time * 0.49 + PHASE;
    float breath = (-sin(time * 0.735) + sin(time * 0.49 + 1.0)) * 0.25 + 0.5;
    float2 u = rot(TILT) * ((pos - CENTRE) * (ZOOM - breath * 0.085));
    float2x2 fold = float2x2(cos(THETA), sin(THETA), -SHEAR, cos(THETA));
    float3 col = float3(0.0);
    for (int n = 1; n <= 84; n++) {
        float i = float(n);
        u.x -= sin(u.y * WARP_FREQ.x + t + i * 0.007) * WARP_AMP.x;
        u.y -= sin(u.x * WARP_FREQ.y - t + i * 0.02) * WARP_AMP.y;
        u = fold * u * SHRINK;
        float2 q = (u - float2(OFFSET + breath * 0.1, 0.0)) * ASPECT;
        float g = GLOW / (dot(q, q) + SOFT) * (0.25 + breath * 0.4);
        float r = length(u);
        float k = sin(i * CYCLE + t * 1.2 + r * HUE_TRAVEL) * 0.5 + 0.5;
        col += g * mix(C1, C2, k) * (0.62 + 0.5 * k) * exp2(-r * FALLOFF);
    }
    float3 x = max(col * GAIN, 0.0);
    col = (x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14);
    col = pow(clamp(col, 0.0, 1.0), float3(0.85, 0.92, 0.98));
    col *= 1.0 - smoothstep(0.5, 1.6, length(pos)) * 0.07;
    col = BG + col * (1.0 - BG);
    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""

/** Ported from "GLSL Sample027" by Yuki (codepen.io/yukiloz7/pen/yLgYpWM): three glowing sine lines, split by colour. */
private const val SINE_GLOW = """
uniform float2 resolution;
uniform float time;
const float xScale = 1.0;
const float yScale = 0.5;
const float distortion = 0.05;

half4 main(float2 fragCoord) {
    float2 p = (fragCoord * 2.0 - resolution) / min(resolution.x, resolution.y);
    float d = length(p) * distortion;
    float r = 0.05 / abs(p.y + sin((p.x * (1.0 + d) + time) * xScale) * yScale);
    float g = 0.05 / abs(p.y + sin((p.x + time) * xScale) * yScale);
    float b = 0.05 / abs(p.y + sin((p.x * (1.0 - d) + time) * xScale) * yScale);
    return half4(half3(clamp(float3(r, g, b), 0.0, 1.0)), 1.0);
}
"""

/**
 * Cobalt Louvre (Originkit): a twisting ribbon of light behind horizontal fluted glass.
 * Preset: 12 twists, full-width ribbon, 10 slats; glow is the accent colour.
 * Dropped: the pointer highlight (no hover on a phone) and the vertical layout.
 */
private const val COBALT_LOUVRE = """
uniform float2 resolution;
uniform float time;
uniform float3 glow;
const float TAU = 6.28318530718;
const float TWISTS = 12.0;
const float WIDTH = 1.0;
const float SLATS = 10.0;
const float GROOVE = 0.4;
const float REFRACT = 0.15;
const float MAGNIFY = 0.45;
const float INTENSITY = 4.42;
const float CENTER = 0.51;
const float SPREAD = 0.44;
const float EDGE_SOFTNESS = 0.26;
const float GROOVE_WIDTH = 0.045;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / resolution;
    float s = uv.y * SLATS;
    float slatUV = fract(s) - 0.5;
    float2 p = uv;
    p.x += slatUV * slatUV * sign(slatUV) * REFRACT;
    p.y = mix(uv.y, (floor(s) + 0.5) / SLATS, MAGNIFY);
    float lx = (fract(clamp(p.x, 0.0, 0.999999)) - 0.5) * 2.0;
    float c = cos(TWISTS * TAU * p.y + time);
    float d1 = lx - WIDTH * c;
    float d2 = lx + WIDTH * c;
    float t2 = EDGE_SOFTNESS * EDGE_SOFTNESS;
    float density = exp(-d1 * d1 / t2) + exp(-d2 * d2 / t2);
    float e = (uv.y - CENTER) / SPREAD;
    float env = exp(-e * e);
    float lens = sqrt(max(cos(3.14159265 * slatUV), 0.0));
    float3 lit = float3(1.0) - exp(-glow * density * env * lens * INTENSITY);
    float rim = smoothstep(0.5 - GROOVE_WIDTH, 0.5, abs(slatUV));
    lit *= mix(1.0, 1.0 - rim, GROOVE);
    return half4(half3(clamp(lit, 0.0, 1.0)), 1.0);
}
"""
