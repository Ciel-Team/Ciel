package app.ciel.haze.ui.screens

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.ciel.haze.R
import app.ciel.haze.playback.EqLayout
import app.ciel.haze.playback.ToneBar
import app.ciel.haze.playback.ToneHandle
import app.ciel.haze.ui.components.ToneCurveBar
import app.ciel.haze.ui.haptics.Haptic
import app.ciel.haze.ui.haptics.rememberHaptics

@Composable
internal fun ToneCurveControl(x: Int, y: Int, enabled: Boolean, onChange: (Int, Int) -> Unit) {
    val currentX by rememberUpdatedState(x)
    val currentY by rememberUpdatedState(y)
    val change by rememberUpdatedState(onChange)
    val haptics = rememberHaptics()
    val description = stringResource(R.string.equalizer_curve_description)
    val tilt = stringResource(R.string.equalizer_tilt)
    val contour = stringResource(R.string.equalizer_contour)
    val brighter = stringResource(R.string.equalizer_curve_brighter)
    val warmer = stringResource(R.string.equalizer_curve_warmer)
    val higher = stringResource(R.string.equalizer_curve_higher)
    val lower = stringResource(R.string.equalizer_curve_lower)
    val reset = stringResource(R.string.equalizer_curve_reset)
    val steps = EqLayout.TONE_STEPS
    fun adjust(nx: Int, ny: Int): Boolean {
        if (!enabled) return false
        change(nx.coerceIn(-steps, steps), ny.coerceIn(-steps, steps))
        return true
    }
    ToneCurveBar(
        x = x,
        y = y,
        accent = MaterialTheme.colorScheme.primary,
        ink = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(150.dp)
            .semantics {
                contentDescription = description
                stateDescription = "$tilt $x, $contour $y"
                if (enabled) customActions = listOf(
                    CustomAccessibilityAction(brighter) { adjust(currentX + 1, currentY) },
                    CustomAccessibilityAction(warmer) { adjust(currentX - 1, currentY) },
                    CustomAccessibilityAction(higher) { adjust(currentX, currentY + 1) },
                    CustomAccessibilityAction(lower) { adjust(currentX, currentY - 1) },
                    CustomAccessibilityAction(reset) { adjust(0, 0) },
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val inset = 16.dp.toPx()
                fun handleAt(position: Offset): ToneHandle =
                    ToneBar.handleAt((position.x - inset) / (size.width - 2 * inset).coerceAtLeast(1f))
                fun gainAt(position: Offset): Int =
                    ToneBar.gainAt((position.y - inset) / (size.height - 2 * inset).coerceAtLeast(1f))
                fun report(handle: ToneHandle, position: Offset) {
                    val next = ToneBar.move(handle, gainAt(position), currentX, currentY)
                    if (next.first != currentX || next.second != currentY) {
                        haptics.play(Haptic.Tick)
                        change(next.first, next.second)
                    }
                }
                var handle = ToneHandle.MID
                detectVerticalDragGestures(
                    onDragStart = { position -> handle = handleAt(position); report(handle, position) },
                    onVerticalDrag = { pointer, _ -> pointer.consume(); report(handle, pointer.position) },
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { position ->
                    val inset = 16.dp.toPx()
                    val handle = ToneBar.handleAt((position.x - inset) / (size.width - 2 * inset).coerceAtLeast(1f))
                    val gain = ToneBar.gainAt((position.y - inset) / (size.height - 2 * inset).coerceAtLeast(1f))
                    val next = ToneBar.move(handle, gain, currentX, currentY)
                    if (next.first != currentX || next.second != currentY) {
                        haptics.play(Haptic.Tick)
                        change(next.first, next.second)
                    }
                }
            },
    )
}
