package app.ciel.haze.ui.replay

import android.graphics.Bitmap
import com.bumptech.glide.gifencoder.AnimatedGifEncoder
import java.io.OutputStream

/** How long each page stays: long enough to read. */
private const val HOLD_MS = 2_500

/** Pages of Wrapped, one after another and looping. Small enough to send, big enough to read. */
internal class LoopingGif(out: OutputStream, private val width: Int = 540, private val height: Int = 960) {
    private val encoder = AnimatedGifEncoder().apply {
        check(start(out)) { "the GIF couldn't be started" }
        setRepeat(0)
        setDelay(HOLD_MS)
    }

    fun add(page: Bitmap) {
        val scaled = Bitmap.createScaledBitmap(page, width, height, true)
        check(encoder.addFrame(scaled)) { "a page couldn't be added" }
    }

    fun finish() {
        check(encoder.finish()) { "the GIF couldn't be finished" }
    }
}
