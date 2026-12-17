package app.ciel.haze.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.ciel.haze.ui.components.backdrop.backdrops.SnapshotBackdrop

internal val LocalSettingsGlassBackdrop = staticCompositionLocalOf<SnapshotBackdrop?> { null }

/**
 * Keep the captured page behind the settings content. The glass panels sample the same
 * capture, so their rendering never includes the panels themselves.
 */
@Composable
internal fun SettingsGlassBackdrop(
    backdrop: SnapshotBackdrop,
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    val image = backdrop.image.takeIf { enabled }
    Box(Modifier.fillMaxSize()) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize().blur(24.dp),
            )
            Box(
                Modifier.fillMaxSize().background(
                    MaterialTheme.colorScheme.background.copy(alpha = 0.68f),
                ),
            )
        }
        CompositionLocalProvider(
            LocalSettingsGlassBackdrop provides backdrop.takeIf { image != null },
            content = content,
        )
    }
}
