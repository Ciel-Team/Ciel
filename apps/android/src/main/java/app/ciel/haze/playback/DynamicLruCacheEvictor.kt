package app.ciel.haze.playback

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import java.util.TreeSet

@UnstableApi
class DynamicLruCacheEvictor(
    @Volatile var maxBytes: Long,
    private val headBytes: Long = DEFAULT_HEAD_BYTES,
    private val headBudgetBytes: Long = DEFAULT_HEAD_BUDGET_BYTES,
) : CacheEvictor {

    /** Free space on the cache's disk; the cache gives way before the phone runs out. */
    @Volatile var freeBytes: () -> Long = { Long.MAX_VALUE }

    private val leastRecentlyUsed = TreeSet<CacheSpan>(::compare)

    private val protectedHeads = TreeSet<CacheSpan>(::compare)
    private var protectedSize = 0L
    private var currentSize = 0L

    private fun isHead(span: CacheSpan): Boolean = span.position < headBytes

    override fun requiresCacheSpanTouches() = true

    override fun onCacheInitialized() = Unit

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != C.LENGTH_UNSET.toLong()) {
            evictCache(cache, length)
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        if (isHead(span) && protectedSize + span.length <= headBudgetBytes) {
            protectedHeads.add(span)
            protectedSize += span.length
        } else {
            leastRecentlyUsed.add(span)
        }
        currentSize += span.length
        evictCache(cache, 0)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        if (protectedHeads.remove(span)) {
            protectedSize -= span.length
        } else {
            leastRecentlyUsed.remove(span)
        }
        currentSize -= span.length
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    fun applyNow(cache: Cache) = evictCache(cache, 0)

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        val limit = limitFor(maxBytes, currentSize, freeBytes())
        while (currentSize + requiredSpace > limit) {
            if (leastRecentlyUsed.isNotEmpty()) {
                cache.removeSpan(leastRecentlyUsed.first())
                continue
            }
            val oldest = protectedHeads.pollFirst() ?: return
            protectedSize -= oldest.length
            leastRecentlyUsed.add(oldest)
        }
    }

    internal companion object {
        const val MIN_FREE_BYTES = 200L * 1024 * 1024

        /** The cache may hold [maxBytes], but never so much that the disk keeps less than [MIN_FREE_BYTES]. */
        fun limitFor(maxBytes: Long, currentSize: Long, freeBytes: Long): Long =
            minOf(maxBytes, currentSize + (freeBytes - MIN_FREE_BYTES).coerceAtMost(maxBytes))

        const val DEFAULT_HEAD_BYTES = 4L * 1024 * 1024

        const val DEFAULT_HEAD_BUDGET_BYTES = 96L * 1024 * 1024

        fun compare(lhs: CacheSpan, rhs: CacheSpan): Int {
            val delta = lhs.lastTouchTimestamp - rhs.lastTouchTimestamp
            return when {
                delta == 0L -> lhs.compareTo(rhs)
                delta < 0L -> -1
                else -> 1
            }
        }
    }
}
