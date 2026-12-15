package de.khplay

import android.content.Context
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.time.LocalDate
import kotlin.random.Random

// Interleave collections so that a large chart or soundtrack can't crowd out the others.
private fun <T> alternate(groups: List<List<T>>, rounds: Int): List<T> = buildList {
    repeat(rounds) { i -> groups.forEach { group -> group.getOrNull(i)?.let(::add) } }
}

internal fun suggestedAlbums(
    favorites: List<Album>, history: List<Song>, feeds: Map<Feed,List<Album>>,
    details: Map<String,AlbumDetails>, seed: Long
): List<Album> {
    val recent = history.map { it.album }.distinctBy { it.url }.take(8)
    val familiar = (recent + favorites).map { it.url }.toSet()
    val favoritesToday = favorites.shuffled(Random(seed))
    val recentToday = recent.shuffled(Random(seed + 1))
    val personal = alternate(listOf(favoritesToday, recentToday), 4).distinctBy { it.url }
    val related = personal.flatMap { details[it.url]?.related.orEmpty() }
        .filterNot { it.url in familiar }.distinctBy { it.url }.shuffled(Random(seed + 2))
    val charts = (feeds[Feed.HalfYear].orEmpty() + feeds[Feed.NewCharts].orEmpty())
        .distinctBy { it.url }.shuffled(Random(seed + 3))
    val new = feeds[Feed.Latest].orEmpty().shuffled(Random(seed + 4))
    return alternate(listOf(personal, related, charts, new), 12)
        .distinctBy { it.url }.take(12)
}

internal fun listeningMix(
    albums: List<Album>, details: Map<String,AlbumDetails>, history: List<Song>,
    seed: Long, minimum: Int
): List<Song> {
    val heard = history.map { it.url }.toSet()
    val groups = albums.map { album ->
        details[album.url]?.songs.orEmpty()
            .shuffled(Random(seed xor album.url.hashCode().toLong()))
            .sortedBy { song ->
                when {
                    !song.eligible(minimum) -> 3
                    song.url in heard -> 2
                    !song.eligible(30) -> 1
                    else -> 0
                }
            }
    }
    val tracks = alternate(groups, 8).distinctBy { it.url }
    // Leave short songs selectable. The playback queue applies the actual minimum.
    return tracks.sortedBy { !it.eligible(minimum) || it.url in heard }.take(32)
}

// Cache a bounded sample of public catalog data, never audio or account credentials.
// A sample is not a full track list: album pages still request the complete album.
private class SampleCache(context: Context) {
    private val cache = context.getSharedPreferences("catalog_samples", Context.MODE_PRIVATE)
    private fun encode(a: Album) = JSONArray(listOf(a.name,a.url,a.artist,a.cover))
    private fun decode(a: JSONArray) = Album(a.getString(0),a.getString(1).albumUrl(),a.getString(2),a.getString(3))

    fun read(): List<AlbumDetails> = runCatching {
        val data = JSONArray(cache.getString("albums","[]"))
        List(data.length()) { i ->
            val entry = data.getJSONArray(i)
            val album = decode(entry.getJSONArray(0))
            val songs = entry.getJSONArray(1)
            val related = entry.getJSONArray(2)
            AlbumDetails(album,List(songs.length()) { j ->
                val row = songs.getJSONArray(j)
                Song(row.getString(0),row.getString(1),row.getString(2),album)
            },List(related.length()) { j -> decode(related.getJSONArray(j)) })
        }
    }.getOrDefault(emptyList())

    fun store(albums: List<AlbumDetails>) {
        val data = JSONArray()
        albums.forEach { d ->
            val tracks = d.songs.take(48).map { JSONArray(listOf(it.name,it.time,it.url)) }
            data.put(JSONArray().put(encode(d.album)).put(JSONArray(tracks))
                .put(JSONArray(d.related.take(16).map(::encode))))
        }
        cache.edit().putString("albums",data.toString()).apply()
    }
}

@Stable
internal class Recommendations(context: Context) {
    private val cache = SampleCache(context)
    var samples by mutableStateOf<Map<String,AlbumDetails>>(emptyMap())
        private set
    var ready by mutableStateOf(false)
        private set
    var revision by mutableIntStateOf(0)
        private set

    suspend fun restore() {
        val cached = withContext(Dispatchers.IO) { cache.read() }
        samples = cached.associateBy { it.album.url } + samples
        ready = true
    }

    fun add(details: AlbumDetails) {
        if (details.songs.isEmpty()) return
        val sample = details.copy(songs=details.songs.shuffled().take(48),related=details.related.take(16))
        samples = (listOf(sample) + samples.values).distinctBy { it.album.url }
            .take(24).associateBy { it.album.url }
    }

    fun remix() { revision++ }

    @Composable
    fun rememberSeed(scene: Scene): Long {
        var day by remember { mutableLongStateOf(LocalDate.now().toEpochDay()) }
        LaunchedEffect(this) {
            restore()
            while (true) {
                delay(60_000)
                day = LocalDate.now().toEpochDay()
            }
        }
        val snapshot = samples
        LaunchedEffect(ready,snapshot) {
            if (ready && snapshot.isNotEmpty()) withContext(Dispatchers.IO) {
                cache.store(snapshot.values.toList())
            }
        }
        return (day * 4 + scene.ordinal) * 1_000_003L + revision
    }
}

@Composable
internal fun LoadSamples(
    album: Album, interactive: Boolean, loaded: (AlbumDetails) -> Unit, failed: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var parsing by remember { mutableStateOf(false) }
    if (!parsing) Lookup(album.url, catalogList=true, background=!interactive, onFailure=failed) { doc ->
        if (!parsing) {
            parsing = true
            scope.launch {
                val details = withContext(Dispatchers.Default) { parseDetails(doc,album) }
                if (details.songs.isEmpty()) failed() else loaded(details)
            }
        }
    }
}
