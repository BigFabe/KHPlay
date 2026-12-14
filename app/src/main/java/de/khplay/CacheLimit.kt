package de.khplay

import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan

// SimpleCache calls this listener while holding its lock. Keep the LRU order
// when the user changes the budget without replacing the active audio source.
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class CacheLimit(mb: Int) : CacheEvictor {
    private val oldest = sortedSetOf(compareBy<CacheSpan>({it.lastTouchTimestamp},{it.key},{it.position}))
    private var bytes = 0L
    private var limit = mb * 1024L * 1024L

    fun resize(cache:Cache, mb:Int) = synchronized(cache) {
        limit = mb * 1024L * 1024L
        trim(cache)
    }
    private fun trim(cache:Cache, incoming:Long=0) {
        while (bytes + incoming > limit && oldest.isNotEmpty()) {
            cache.removeSpan(oldest.first())
        }
    }
    override fun onCacheInitialized() = Unit
    override fun requiresCacheSpanTouches() = true
    override fun onStartFile(cache:Cache,key:String,position:Long,length:Long) {
        if (length>0) trim(cache, length)
    }
    override fun onSpanAdded(cache:Cache, span:CacheSpan) {
        if (oldest.add(span)) bytes += span.length
        trim(cache)
    }
    override fun onSpanRemoved(cache:Cache, span:CacheSpan) {
        if (oldest.remove(span)) bytes -= span.length
    }
    override fun onSpanTouched(cache:Cache,oldSpan:CacheSpan,newSpan:CacheSpan) {
        onSpanRemoved(cache,oldSpan)
        onSpanAdded(cache,newSpan)
    }
}
