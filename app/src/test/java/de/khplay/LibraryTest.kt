package de.khplay

import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class LibraryTest {
    private val prefix = "/game-soundtracks/album/"
    private fun catalog(n:Int) = Jsoup.parse((1..n).joinToString("", "<table>","</table>") {
        """<tr><td><a href="${prefix}game$it"><img src="/cover$it.jpg"></a></td>
           <td>$it.</td><td><a href="${prefix}game$it">Game $it</a></td></tr>"""
    },BASE)

    @Test fun chartsKeepRanksAndCovers() {
        for(feed in listOf(Feed.HalfYear,Feed.NewCharts)) {
            val albums=parseFeed(catalog(100),feed)
            assertEquals(100,albums.size)
            assertEquals("Game 10",albums[9].name)
            assertEquals("$BASE/cover100.jpg",albums.last().cover)
            assertTrue(parseFeed(catalog(99),feed).isEmpty())
        }
        assertEquals(120,parseFeed(catalog(120),Feed.Latest).size)
    }

    @Test fun coverQualityAndFallbacks() {
        val folder = "https://art.example/soundtracks/game/"
        val file = "Front%20Cover.png?v=2"
        val small = folder + "thumbs_small/" + file
        val thumb = folder + "thumbs/" + file
        val original = folder + file
        assertEquals(listOf(original, thumb, small), coverSources(small, true))
        assertEquals(listOf(original, thumb), coverSources(thumb, true))
        assertEquals(listOf(thumb, small), coverSources(small, false))
        assertEquals(listOf(original), coverSources(original, true))
        val local = "file:///android_asset/thumbs/art.jpg"
        assertEquals(listOf(local), coverSources(local, true))
        assertTrue(coverSources("", true).isEmpty())
    }

    @Test fun originalCoverBelongsToChosenAlbum() {
        val album=Album("Test","$BASE${prefix}test")
        val doc=Jsoup.parse("""<div id="pageContent">
          <img src="/soundtracks/other/thumbs/front.jpg">
          <a href="/soundtracks/test/front.jpg"><img src="/soundtracks/test/thumbs/front.jpg"></a></div>""",BASE)
        assertEquals("$BASE/soundtracks/test/front.jpg",album.withCoverFrom(doc).cover)
    }

    @Test fun scrobblingRequiresRealListeningTime() {
        assertFalse(scrobbleDue(30000,30000))
        assertFalse(scrobbleDue(120000,59999))
        assertTrue(scrobbleDue(120000,60000))
        assertFalse(scrobbleDue(900000,239999))
        assertTrue(scrobbleDue(900000,240000))
    }

    @Test fun signatureUsesSortedKeysAndUtf8() {
        val params=mapOf("method" to "track.scrobble","artist" to "Björk","api_key" to "abc")
        assertEquals("0e196efbfeb7592b2f492c847d95f485",signLastFm(params,"secret"))
    }

    @Test fun recommendationsAreScopedToTheRelatedAlbumsTable() {
        val album=Album("Demo","$BASE${prefix}demo")
        val doc=Jsoup.parse("""<div id="pageContent">
          <h2>Full name</h2><p>Year: 2020</p>
          <a href="${prefix}unrelated">Other link</a>
          <table><tr><td><a href="${prefix}demo/01.mp3">Overture</a></td><td>1:23</td></tr></table>
          <table class="related-albums"><tr><td>
          <a href="${prefix}second"><img src="/art.jpg"><p>Second</p></a>
          <a href="${prefix}second">Duplicate</a><a href="${prefix}demo">This album</a>
          </td></tr></table></div>""",BASE)
        val details=parseDetails(doc,album)
        assertEquals("Full name",details.album.name)
        assertEquals("2020",details.year)
        assertEquals("Overture",details.songs.single().name)
        assertEquals(Album("Second","$BASE${prefix}second",cover="$BASE/art.jpg"),details.related.single())
    }
}
