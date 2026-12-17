package app.ciel.haze.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.ciel.haze.playback.ToneBar
import app.ciel.haze.playback.ToneHandle

/** Draws the same tone bar on phones and TVs. The caller supplies input handling. */
@Composable
fun ToneCurveBar(
    x: Int,
    y: Int,
    accent: Color,
    ink: Color,
    modifier: Modifier = Modifier,
    selected: ToneHandle? = null,
) {
    Canvas(modifier) {
        val inset = 16.dp.toPx()
        val width = (size.width - 2 * inset).coerceAtLeast(1f)
        val height = (size.height - 2 * inset).coerceAtLeast(1f)
        fun point(t: Float) = Offset(inset + width * t, inset + height * (1f - ToneBar.shape(t, x, y)) / 2f)
        for (fraction in listOf(0f, .5f, 1f)) {
            val xx = inset + width * fraction
            drawLine(ink.copy(alpha = .12f), Offset(xx, inset), Offset(xx, inset + height), 1.dp.toPx())
        }
        drawLine(ink.copy(alpha = .23f), Offset(inset, inset + height / 2),
            Offset(inset + width, inset + height / 2), 1.dp.toPx())
        val path = Path().apply {
            val first = point(0f)
            moveTo(first.x, first.y)
            for (i in 1..100) {
                val p = point(i / 100f)
                lineTo(p.x, p.y)
            }
        }
        drawPath(path, accent.copy(alpha = .16f), style = Stroke(12.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path, Brush.horizontalGradient(listOf(accent.copy(alpha = .65f), accent, accent.copy(alpha = .8f))),
            style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
        ToneHandle.entries.forEachIndexed { index, handle ->
            val p = point(index / 2f)
            val radius = if (selected == handle) 9.dp.toPx() else 6.dp.toPx()
            drawCircle(accent, radius + 2.dp.toPx(), p)
            drawCircle(Color.White, radius - 1.dp.toPx(), p)
        }
    }
}
