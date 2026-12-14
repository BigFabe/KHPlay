package de.khplay

import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class FavoritesTest {
    @Test fun relativeAgesBecomeSeconds() {
        assertEquals(25 * 60L, parseAgo("25 minutes ago"))
        assertEquals(3 * 86_400L, parseAgo(" 3 days ago "))
        assertEquals(3_600L, parseAgo("an hour ago"))
        assertEquals(86_400L, parseAgo("a day ago"))
        assertEquals(2 * 31_536_000L, parseAgo("2 years ago"))
        assertNull(parseAgo("sometime"))
    }

    @Test fun favoritesSortByAddedNameYearAndCatalog() {
        val doc = Jsoup.parse("""<table>
          <tr><td data-added="3 days ago" data-id="11297"><a href="/game-soundtracks/album/dkc">Donkey Kong Country (Wii U) (2014)</a></td></tr>
          <tr><td data-added="25 minutes ago" data-id="7066"><a href="/game-soundtracks/album/bf4">Battlefield 4 (2013)</a></td></tr>
          <tr><td data-added="24 minutes ago" data-id="114776"><a href="/game-soundtracks/album/ds2">Death Stranding 2 (PS5) (2025)</a></td></tr>
          <tr><td data-added="" data-id=""><a href="/game-soundtracks/album/x">Animal Crossing</a></td></tr>
        </table>""", BASE)
        val info = parseFavoriteInfo(doc, 1_000_000)
        val albums = parseAlbums(doc)
        fun order(sort: FavoriteSort) = sortFavorites(albums, info, sort).map { it.url.substringAfterLast('/') }
        assertEquals(listOf("ds2", "bf4", "dkc", "x"), order(FavoriteSort.Added))
        assertEquals(listOf("x", "bf4", "ds2", "dkc"), order(FavoriteSort.Name))
        assertEquals(listOf("ds2", "dkc", "bf4", "x"), order(FavoriteSort.Year))
        assertEquals(listOf("ds2", "dkc", "bf4", "x"), order(FavoriteSort.Catalog))
        assertEquals(2014, releaseYear("Donkey Kong Country (Wii U) (gamerip) (2014)"))
    }
}
