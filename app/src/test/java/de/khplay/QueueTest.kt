package de.khplay

import org.junit.Assert.*
import org.junit.Test

class QueueTest {
    private val songs=listOf("0:07","0:30","0:17","1:00","0:01","1:10:22").mapIndexed { i,t ->
        Song("Track $i",t,"url-$i",Album("Test","test"))
    }

    @Test fun thresholdIsInclusiveAndZeroDisablesIt() {
        assertEquals(1,automaticStart(songs,30,false))
        assertEquals(listOf(1,3,5),queueIndices(songs,1,30))
        assertEquals(songs.indices.toList(),queueIndices(songs,0,0))
        assertEquals(4222,songs.last().seconds())
        assertTrue(songs.first().copy(time="").eligible(30))
    }

    @Test fun manualExceptionIsOnlyForTheTappedTrack() {
        assertEquals(listOf(1,2,3,5),queueIndices(songs,2,30))
        assertEquals(listOf(1,3,5),queueIndices(songs,3,30))
        assertEquals(listOf(2),queueIndices(songs,2,5000))
        assertNull(automaticStart(songs,5000,false))
        assertNull(automaticStart(songs,5000,true))
    }

    @Test fun shufflePlaysTappedSongThenEligibleTracksOnly() {
        repeat(30) {
            assertTrue(automaticStart(songs,30,true) in listOf(1,3,5))
            val queue=queueIndices(songs,2,30)
            val order=shuffledIndices(queue.size,queue.indexOf(2)).map { queue[it] }
            assertEquals(2,order.first())
            assertEquals(listOf(1,3,5),order.drop(1).sorted())
        }
    }

    @Test fun albumHistoryKeepsTheLatestOccurrenceAndFiftyDistinctAlbums() {
        val albums = (0..60).map { Album("Album $it","https://example.org/$it") }
        val replay = albums[3].copy(name="Updated",url=albums[3].url+"/")
        val history = recentAlbums(listOf(replay)+albums)
        assertEquals(50,history.size)
        assertEquals(replay,history.first())
        assertFalse(albums[3] in history)
        assertEquals(albums[49],history.last())
    }

    @Test fun recentSongsAreUniqueAndBounded() {
        val recent=(0..60).map { songs.first().copy(url="song-$it") }
        val replay=recent[4]
        val updated=recentWith(recent,replay)
        assertEquals(50,updated.size)
        assertEquals(replay,updated.first())
        assertEquals(1,updated.count { it.url==replay.url })
    }
}
