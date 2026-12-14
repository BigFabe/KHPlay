package de.khplay

import org.junit.Assert.*
import org.junit.Test

class DiscoverTest {
    private fun album(n: Int) = Album("Game $n", "$BASE/game-soundtracks/album/game$n", cover = "$BASE/c$n.jpg")
    private fun song(a: Album, n: Int, time: String = "2:00") = Song("Track $n", time, a.url + "/$n.mp3", a)

    @Test fun recentSearchesStayUniqueAndBounded() {
        var list = emptyList<String>()
        (1..10).forEach { list = addSearch(list, "zelda $it") }
        list = addSearch(list, "  ZELDA 5 ")
        assertEquals(8, list.size)
        assertEquals("ZELDA 5", list.first())
        assertEquals(1, list.count { it.equals("zelda 5", true) })
        assertEquals(list, addSearch(list, "   "))
    }

    @Test fun browsingPrefersUnknownAlbumsAndChangesWithSeed() {
        val feeds = mapOf(Feed.Latest to (1..30).map(::album), Feed.HalfYear to (20..60).map(::album))
        val familiar = (1..10).map { album(it).url }.toSet()
        val first = browseAlbums(feeds, emptyMap(), familiar, 1)
        assertEquals(24, first.size)
        assertTrue(first.none { it.url in familiar })
        assertEquals(first.size, first.distinctBy { it.url }.size)
        assertNotEquals(first, browseAlbums(feeds, emptyMap(), familiar, 2))
        assertEquals(first, browseAlbums(feeds, emptyMap(), familiar, 1))
    }

    @Test fun suggestionsMixPersonalChartsAndNewAlbums() {
        val favorite = album(1)
        val related = album(2)
        val details = mapOf(favorite.url to AlbumDetails(favorite, listOf(song(favorite, 1)), listOf(related)))
        val feeds = mapOf(Feed.Latest to (10..20).map(::album), Feed.HalfYear to (30..40).map(::album))
        val picks = suggestedAlbums(listOf(favorite), emptyList(), feeds, details, 7)
        assertEquals(12, picks.size)
        assertTrue(favorite in picks && related in picks)
        assertTrue(picks.any { it in feeds.getValue(Feed.Latest) } && picks.any { it in feeds.getValue(Feed.HalfYear) })
        assertNotEquals(picks, suggestedAlbums(listOf(favorite), emptyList(), feeds, details, 8))
    }

    @Test fun mixPutsShortAndHeardSongsLast() {
        val a = album(1)
        val songs = listOf(song(a, 1, "0:10"), song(a, 2, "3:00"), song(a, 3, "4:00"))
        val details = mapOf(a.url to AlbumDetails(a, songs, emptyList()))
        val mix = listeningMix(listOf(a), details, listOf(songs[1]), 3, 30)
        assertEquals(songs[2], mix.first())
        assertEquals(3, mix.size)
    }
}
