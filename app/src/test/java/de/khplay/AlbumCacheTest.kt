package de.khplay

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AlbumCacheTest {
    @get:Rule val folder = TemporaryFolder()
    private val album = Album("Pokémon Pokopia", "$BASE/game-soundtracks/album/pok%C3%A9mon", cover = "$BASE/cover.jpg")
    private val full = AlbumDetails(album, List(144) {
        Song("Track $it", "3:07", "${album.url}/$it.mp3", album)
    }, List(20) { Album("Other $it", "$BASE/other-$it") }, "2026")

    @Test fun fullAlbumSurvivesRestartAndFailedRefresh() {
        val cache = AlbumCache(folder.root)
        assertNull(cache.read(album.url))
        cache.store(full)
        cache.store(full.copy(songs = emptyList()))
        assertEquals(full, AlbumCache(folder.root).read(album.url))
        val updated = full.copy(year = "2027")
        cache.store(updated)
        assertEquals(updated, cache.read(album.url))
    }

    @Test fun truncatedOrEvictedFilesAreCacheMisses() {
        val cache = AlbumCache(folder.root)
        cache.store(full)
        val file = folder.root.walk().single { it.isFile }
        file.writeBytes(file.readBytes().take(100).toByteArray())
        assertNull(cache.read(album.url))
        file.delete()
        assertNull(cache.read(album.url))
    }
}
