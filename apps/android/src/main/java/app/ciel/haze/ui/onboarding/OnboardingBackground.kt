package app.ciel.haze.ui.onboarding

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.ciel.haze.ui.background.CielBackgroundVideo
import app.ciel.haze.ui.replay.replayFlow

@Composable
internal fun OnboardingBackground() {
    var failed by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val effect = remember(density) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val blurPx = with(density) { 8.dp.toPx() }
            RenderEffect.createChainEffect(
                RenderEffect.createColorFilterEffect(
                    ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.1f) }),
                ),
                RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP),
            ).asComposeRenderEffect()
        } else null
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF02040A))) {
        if (failed) {
            Box(Modifier.fillMaxSize().replayFlow())
        } else {
            CielBackgroundVideo(
                modifier = Modifier.fillMaxSize().graphicsLayer { renderEffect = effect },
                fallbackColor = Color(0xFF02040A),
                onFailure = { failed = true },
            )
        }
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(
                    Brush.radialGradient(
                        0f to Color(0x8F030816),
                        0.78f to Color(0xC202040C),
                        1f to Color(0xC202040C),
                        center = Offset(size.width / 2, size.height * 0.35f),
                        radius = size.maxDimension * 0.75f,
                    ),
                )
            },
        )
    }
}
