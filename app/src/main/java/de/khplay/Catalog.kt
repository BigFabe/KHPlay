package de.khplay

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.json.JSONArray
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

const val HOST = "downloads.khinsider.com"
const val BASE = "https://$HOST"

data class Album(val name: String, val url: String, val artist: String = "KHInsider", val cover: String = "")

// WebView serializes non-ASCII characters in hrefs, while Jsoup can return the
// literal spelling. Preserve existing escapes and literal '+' in path segments.
private val nonAscii = Regex("[^\u0000-\u007F]+")
internal fun String.encodedPath(): String =
    nonAscii.replace(this) { java.net.URLEncoder.encode(it.value, "UTF-8") }

internal fun String.albumUrl(): String = substringBefore('?').substringBefore('#').trimEnd('/').encodedPath()

private val coverThumbnail = Regex("""^(https://[^/]+/soundtracks/[^/?#]+/)thumbs(?:_small)?/([^/?#]+(?:[?#].*)?)$""")

internal fun coverSources(cover: String, large: Boolean): List<String> {
    if (cover.isBlank()) return emptyList()
    val (folder, file) = coverThumbnail.matchEntire(cover)?.destructured ?: return listOf(cover)
    return buildList {
        if (large) add(folder + file)
        add(folder + "thumbs/" + file)
        if (cover != last()) add(cover)
    }
}

fun Album.withCoverFrom(doc: Document): Album {
    if (cover.startsWith("file:///android_asset/")) return this
    // Restrict artwork to this album. Related albums also have thumbnails on this page.
    val path = "/soundtracks/${url.albumUrl().substringAfterLast('/')}/"
    val img = doc.select("#pageContent img[src]").firstOrNull {
        it.absUrl("src").encodedPath().contains(path)
    } ?: return this
    val original = img.closest("a")?.absUrl("href")?.takeIf {
        it.startsWith("https://") && it.encodedPath().contains(path) &&
            it.substringBefore('?').substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png", "webp")
    }
    val image = original ?: img.absUrl("src").takeIf { it.startsWith("https://") } ?: return this
    return copy(cover = image)
}

data class Song(val name: String, val time: String, val url: String, val album: Album) {
    fun encode() = JSONArray(listOf(name,time,url,album.name,album.url,album.artist,album.cover)).toString()
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun item(mp3:Boolean) = MediaItem.Builder().setCustomCacheKey(if(mp3) "mp3" else "flac").setUri(url).setMediaId(encode())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(name).setArtist(album.name).setAlbumTitle(album.name)
            .setArtworkUri(album.cover.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .build()).build()
    companion object {
        fun decode(id: String) = JSONArray(id).run {
            Song(getString(0),getString(1),getString(2),Album(getString(3),getString(4).albumUrl(),getString(5),getString(6)))
        }
    }
}

fun parseAlbums(doc: Document): List<Album> {
    val prefix = "$BASE/game-soundtracks/album/"
    return doc.select("a[href*=/game-soundtracks/album/]").mapNotNull { a ->
        val url = a.absUrl("href").albumUrl()
        val name = a.text().trim()
        if (!url.startsWith(prefix) || '/' in url.removePrefix(prefix) || name.isBlank()) return@mapNotNull null
        val img = a.closest("tr")?.selectFirst("img")
        Album(name, url, cover = img?.absUrl("src").orEmpty())
    }.distinctBy { it.url }
}

fun parseSongs(doc: Document, album: Album): List<Song> {
    val prefix = album.url.albumUrl() + "/"
    return doc.select("tr").mapNotNull { row ->
        val links = row.select("a[href]").filter { it.absUrl("href").encodedPath().startsWith(prefix) &&
            it.attr("href").endsWith(".mp3",true) }
        val link = links.firstOrNull { it.text().isNotBlank() && it.text() != "get_app" } ?: return@mapNotNull null
        val time = row.select("td").map { it.text().trim() }.firstOrNull {
            it.matches(Regex("""\d{1,3}:\d\d(:\d\d)?"""))
        }.orEmpty()
        Song(link.text(),time,link.absUrl("href"),album)
    }.distinctBy { it.url }
}

object Streams {
    private val sources = ConcurrentHashMap<String,Uri>()
    fun invalidate(url: String) { sources.remove("mp3:$url"); sources.remove("flac:$url") }
    fun get(page: String, format: String): Uri = sources.getOrPut("$format:$page") {
        if (!page.startsWith("$BASE/game-soundtracks/album/")) throw IOException("Unbekannte Quelle")
        val doc = Jsoup.connect(page).timeout(15000).get()
        val link = doc.selectFirst("a[href$=.$format]")?.absUrl("href")
            ?: doc.selectFirst("audio[src]")?.absUrl("src")
            ?: throw IOException("Kein Stream gefunden")
        val uri = Uri.parse(link)
        if (uri.scheme != "https" || uri.host?.let { it=="vgmtreasurechest.com" || it.endsWith(".vgmtreasurechest.com") || it==HOST } != true)
            throw IOException("Unbekannter Musikserver")
        uri
    }
}
