package de.khplay

import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class FavoritesTest {
    @Test fun pokemonFavoritesMatchCatalogTracksCoversAndWebView() {
        for (slug in listOf("pokémon-pokopia-switch-2-gamerip-2026", "pokémon-legends-za-switch-switch-2-gamerip-2025")) {
            val path = "/game-soundtracks/album/$slug"
            val encoded = path.replace("é", "%C3%A9")
            val favorites = Jsoup.parse("""<table><tr><td data-id="123">
                <a href="$encoded/?ref=list">Favorite</a></td></tr></table>""", BASE)
            val favorite = parseAlbums(favorites).single()
            val catalog = parseAlbums(Jsoup.parse("""<a href="$path">Catalog</a>""", BASE)).single()
            assertEquals("$BASE$encoded", catalog.url)
            assertEquals(catalog.url, favorite.url)
            assertEquals(123L, parseFavoriteInfo(favorites, 0)[catalog.url]?.id)
            val album = Jsoup.parse("""<div id="pageContent">
                <a href="/soundtracks/$slug/front.jpg"><img src="/soundtracks/$slug/thumbs/front.jpg"></a>
                <table><tr><td><a href="$path/01.mp3">Title Theme</a></td></tr>
                <tr><td><a href="$encoded/02.mp3">Second</a></td></tr>
                <tr><td><a href="$path-extra/03.mp3">Other album</a></td></tr></table></div>""", BASE)
            val details = parseDetails(album, favorite)
            assertEquals(listOf("Title Theme", "Second"), details.songs.map { it.name })
            assertEquals("$BASE/soundtracks/$slug/front.jpg", details.album.cover)
        }
        assertEquals("a+b%20c%C3%A9", "a+b%20cé".albumUrl())
    }

    @Test fun heartSpinnerOnlyFollowsQueuedAlbums() {
        val changes = FavoriteChanges()
        val first = Album("Pokopia", "one")
        val second = Album("Z-A", "two")
        changes.enqueue(first, true)
        assertTrue(changes.busy(first.copy(name = "Pokémon Pokopia")))
        assertFalse(changes.busy(second))
        changes.enqueue(first, true)
        changes.enqueue(second, false)
        assertEquals(first to true, changes.pending)
        changes.confirmed()
        assertFalse(changes.busy(first))
        assertEquals(second to false, changes.pending)
        changes.clear()
        assertFalse(changes.busy(second))
        assertNull(changes.pending)
    }

    @Test fun relativeAgesBecomeSeconds() {
        assertEquals(25 * 60L, parseAgo("25 minutes ago"))
        assertEquals(3 * 86_400L, parseAgo(" 3 days ago "))
        assertEquals(3_600L, parseAgo("an hour ago"))
        assertEquals(86_400L, parseAgo("a day ago"))
        assertEquals(2 * 31_536_000L, parseAgo("2 years ago"))
        assertNull(parseAgo("sometime"))
    }

    @Test fun refreshPreservesKnownOrderWhenAgesRoundTogether() {
        val a = Album("A", "a")
        val z = Album("Z", "z")
        val first = mergeFavoriteOrder(listOf(a, z), mapOf(
            "z" to FavoriteInfo(200, 1), "a" to FavoriteInfo(100, 2)
        ), emptyList())
        assertEquals(listOf(z, a), first)
        val tied = mapOf("a" to FavoriteInfo(300, 2), "z" to FavoriteInfo(300, 1))
        val saved = first.map { it.url }
        assertEquals(first, mergeFavoriteOrder(listOf(a, z), tied, saved))
        val new = Album("New", "new")
        assertEquals(listOf(new, z, a), mergeFavoriteOrder(listOf(a, new, z), tied, saved))
        val removed = mergeFavoriteOrder(listOf(z), emptyMap(), saved)
        assertEquals(listOf(z), removed)
        assertEquals(listOf(a, z), mergeFavoriteOrder(first, tied, removed.map { it.url }))
    }

    @Test fun favoritesSortByAddedNameYearAndCatalog() {
        val doc = Jsoup.parse("""<table>
          <tr><td data-added="3 days ago" data-id="11297"><a href="/game-soundtracks/album/dkc">Donkey Kong Country (Wii U) (2014)</a></td></tr>
          <tr><td data-added="25 minutes ago" data-id="7066"><a href="/game-soundtracks/album/bf4">Battlefield 4 (2013)</a></td></tr>
          <tr><td data-added="24 minutes ago" data-id="114776"><a href="/game-soundtracks/album/ds2">Death Stranding 2 (PS5) (2025)</a></td></tr>
          <tr><td data-added="" data-id=""><a href="/game-soundtracks/album/x">Animal Crossing</a></td></tr>
        </table>""", BASE)
        val info = parseFavoriteInfo(doc, 1_000_000)
        val albums = mergeFavoriteOrder(parseAlbums(doc), info, emptyList())
        fun order(sort: FavoriteSort) = sortFavorites(albums, info, sort).map { it.url.substringAfterLast('/') }
        assertEquals(listOf("ds2", "bf4", "dkc", "x"), order(FavoriteSort.Added))
        assertEquals(listOf("x", "bf4", "ds2", "dkc"), order(FavoriteSort.Name))
        assertEquals(listOf("ds2", "dkc", "bf4", "x"), order(FavoriteSort.Year))
        assertEquals(listOf("ds2", "dkc", "bf4", "x"), order(FavoriteSort.Catalog))
        assertEquals(2014, releaseYear("Donkey Kong Country (Wii U) (gamerip) (2014)"))
    }
}
