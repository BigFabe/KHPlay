package de.khplay

import android.content.SharedPreferences
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.Futures
import kotlin.random.Random

const val MIN_SECONDS = "min_duration_seconds"

fun Song.seconds(): Int? {
    val parts=time.split(':')
    if(parts.size !in 2..3) return null
    return parts.fold(0) { total,item -> total*60+(item.toIntOrNull() ?: return null) }
}

fun Song.eligible(minimum:Int) = (seconds() ?: Int.MAX_VALUE) >= minimum

fun automaticStart(songs:List<Song>, minimum:Int, shuffle:Boolean):Int? {
    val allowed=songs.indices.filter { songs[it].eligible(minimum) }
    return if(shuffle) allowed.randomOrNull() else allowed.firstOrNull()
}

// A tapped track is allowed once even if it is shorter than the minimum.
fun queueIndices(songs:List<Song>, start:Int, minimum:Int) =
    songs.indices.filter { it==start || songs[it].eligible(minimum) }

fun shuffledIndices(size:Int,start:Int) =
    (listOf(start)+(0 until size).filter { it!=start }.shuffled()).toIntArray()

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class Queue(private val player:ExoPlayer, private val settings:SharedPreferences) :
    MediaSession.Callback,Player.Listener {
    private var original=emptyList<Song>()
    private var oneTime:String?=null
    private var resetOrder=false
    private val minimum get()=settings.getInt(MIN_SECONDS,0)

    init { player.addListener(this) }

    override fun onSetMediaItems(session:MediaSession,controller:MediaSession.ControllerInfo,
        mediaItems:List<MediaItem>,startIndex:Int,startPositionMs:Long):
        com.google.common.util.concurrent.ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        original=mediaItems.map { Song.decode(it.mediaId) }
        val start=startIndex.coerceAtLeast(0)
        val indices=queueIndices(original,start,minimum)
        oneTime=original.getOrNull(start)?.takeUnless { it.eligible(minimum) }?.url
        resetOrder=true
        return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(
            indices.map { mediaItems[it] },indices.indexOf(start),startPositionMs))
    }

    override fun onTimelineChanged(timeline:Timeline, reason:Int) {
        if(resetOrder && reason==Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
            resetOrder=false
            orderFromCurrent()
        }
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled:Boolean) {
        if(shuffleModeEnabled) orderFromCurrent()
    }

    private fun orderFromCurrent() {
        val count=player.mediaItemCount
        if(!player.shuffleModeEnabled || count<2 || player.currentMediaItemIndex !in 0 until count) return
        val order=shuffledIndices(count,player.currentMediaItemIndex)
        player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order,Random.nextLong()))
    }

    override fun onMediaItemTransition(mediaItem:MediaItem?,reason:Int) {
        val short=oneTime ?: return
        if(mediaItem==null || Song.decode(mediaItem.mediaId).url==short) return
        oneTime=null
        val index=(0 until player.mediaItemCount).firstOrNull {
            Song.decode(player.getMediaItemAt(it).mediaId).url==short
        }
        if(index!=null) player.removeMediaItem(index)
    }

    fun update(formatChanged:Boolean) {
        val current=player.currentMediaItem ?: return
        val currentUrl=Song.decode(current.mediaId).url
        val index=original.indexOfFirst { it.url==currentUrl }
        if(index<0) return
        val indices=queueIndices(original,index,minimum)
        oneTime=original[index].takeUnless { it.eligible(minimum) }?.url
        val mp3=settings.getBoolean(MP3,false)
        val items=indices.map { original[it].item(mp3) }
        val cursor=indices.indexOf(index)
        if(formatChanged && player.playbackState!=Player.STATE_ENDED) {
            player.setMediaItems(items,cursor,player.currentPosition)
            player.prepare()
        } else {
            // Keep the existing source and buffer for the song being heard.
            player.replaceMediaItems(player.currentMediaItemIndex+1,player.mediaItemCount,items.drop(cursor+1))
            player.replaceMediaItems(0,player.currentMediaItemIndex,items.take(cursor))
        }
        orderFromCurrent()
    }
}
