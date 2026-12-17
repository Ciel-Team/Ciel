package app.ciel.haze.ui.tv.dialogs

import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.playback.ToneBar
import app.ciel.haze.playback.ToneHandle
import app.ciel.haze.ui.components.ToneCurveBar
import app.ciel.haze.ui.tv.components.TvButton
import app.ciel.haze.ui.tv.theme.TvGlass
import app.ciel.haze.ui.tv.theme.TvType

@Composable
internal fun TvToneCurve(enabled: Boolean) {
    val x by AppSettings.equalizerToneX.collectAsState()
    val y by AppSettings.equalizerToneY.collectAsState()
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var editing by remember { mutableStateOf(false) }
    var handle by remember { mutableStateOf(ToneHandle.MID) }
    LaunchedEffect(focused) { if (!focused) editing = false }
    ToneCurveBar(
        x = x,
        y = y,
        accent = Color.White,
        ink = Color.White,
        selected = handle.takeIf { focused },
        modifier = Modifier.fillMaxWidth().height(120.dp)
            .onKeyEvent { event ->
                if (!enabled || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val key = event.nativeKeyEvent.keyCode
                if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
                    editing = !editing
                    return@onKeyEvent true
                }
                if (!editing) return@onKeyEvent false
                when (key) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> handle = ToneHandle.entries[(handle.ordinal - 1).coerceAtLeast(0)]
                    KeyEvent.KEYCODE_DPAD_RIGHT -> handle = ToneHandle.entries[(handle.ordinal + 1).coerceAtMost(2)]
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                        val gain = when (handle) {
                            ToneHandle.LOW -> -x
                            ToneHandle.MID -> y
                            ToneHandle.HIGH -> x
                        }
                        val next = ToneBar.move(handle, gain + if (key == KeyEvent.KEYCODE_DPAD_UP) 1 else -1, x, y)
                        AppSettings.setEqualizerTone(next.first, next.second)
                    }
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable(interactionSource = interaction),
    )
    Spacer(Modifier.height(6.dp))
    val label = when (handle) {
        ToneHandle.LOW -> "Low"
        ToneHandle.MID -> "Midrange"
        ToneHandle.HIGH -> "High"
    }
    Text(label, style = TvType.Caption, color = TvGlass.TextSecondary)
    Text(if (editing) "Use left and right to select, up and down to adjust." else "Select the curve to adjust.",
        style = TvType.Caption, color = TvGlass.TextTertiary)
    TvButton(text = "Restore tone defaults", onClick = { AppSettings.setEqualizerTone(0, 0) }, enabled = enabled)
}
