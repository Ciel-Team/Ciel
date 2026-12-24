package app.ciel.haze.playback.karaoke

import app.ciel.haze.playback.smart.VocalTracker

/**
 * A vocals mask laid out as stems, so vocals-only Karaoke goes through the same cut as the full
 * model: the voice, and everything else as "other".
 */
fun VocalTracker.VocalMask.asStems(): StemSeparator.Stems {
    require(bins == StemSeparator.BINS) { "a mask of $bins bins" }
    val stems = ByteArray(StemSeparator.STEMS * values.size)
    values.copyInto(stems, StemSeparator.VOCALS * values.size)
    val rest = StemSeparator.OTHER * values.size
    for (i in values.indices) stems[rest + i] = (255 - (values[i].toInt() and 0xFF)).toByte()
    return StemSeparator.Stems(stems, frames)
}
