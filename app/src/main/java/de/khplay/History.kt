package de.khplay

import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import org.json.JSONArray

private const val HISTORY="recent_songs"
private const val ALBUM_HISTORY="recent_albums"

internal fun recentAlbums(albums: List<Album>) = albums.distinctBy { it.url.albumUrl() }.take(50)

private fun readAlbums(prefs: SharedPreferences): List<Album> {
    val json = prefs.getString(ALBUM_HISTORY,null)
    if (json != null) runCatching {
        val entries = JSONArray(json)
        return List(entries.length()) { i ->
            val a = entries.getJSONArray(i)
            Album(a.getString(0),a.getString(1),a.getString(2),a.getString(3))
        }
    }
    // Existing installs can populate the album shelf from their song history.
    return recentAlbums(readRecent(prefs).map { it.album })
}

fun recentWith(songs:List<Song>, song:Song):List<Song> =
    (listOf(song)+songs.filterNot { it.url==song.url }).take(50)

fun readRecent(prefs:SharedPreferences):List<Song> = runCatching {
    val items=JSONArray(prefs.getString(HISTORY,"[]"))
    List(items.length()) { Song.decode(items.getString(it)) }
}.getOrDefault(emptyList())

class HistoryListener(private val prefs:SharedPreferences): Player.Listener {
    private var last:String?=null
    override fun onMediaItemTransition(mediaItem:androidx.media3.common.MediaItem?,reason:Int) {
        last=null
    }
    override fun onEvents(player:Player,events:Player.Events) {
        if(!player.isPlaying) return
        val id=player.currentMediaItem?.mediaId ?: return
        if(id==last) return
        last=id
        val song=Song.decode(id)
        val recent=recentWith(readRecent(prefs),song)
        val albums=recentAlbums(listOf(song.album)+readAlbums(prefs))
        val encoded=JSONArray()
        albums.forEach { encoded.put(JSONArray(listOf(it.name,it.url,it.artist,it.cover))) }
        prefs.edit().putString(HISTORY,JSONArray(recent.map { it.encode() }).toString())
            .putString(ALBUM_HISTORY,encoded.toString()).apply()
    }
}

@Composable
fun rememberRecent(prefs: SharedPreferences) = rememberHistory(prefs,HISTORY,::readRecent)

@Composable
fun rememberRecentAlbums(prefs: SharedPreferences) = rememberHistory(prefs,ALBUM_HISTORY,::readAlbums)

@Composable
private fun <T> rememberHistory(prefs: SharedPreferences, name: String, read: (SharedPreferences) -> List<T>): List<T> {
    var recent by remember(prefs,name) { mutableStateOf(read(prefs)) }
    DisposableEffect(prefs,name) {
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
            if(key==name) recent=read(prefs)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return recent
}

@Composable
fun RecentRow(albums:List<Album>, open:(Album)->Unit, seeAll:()->Unit) {
    FeedHeader(stringResource(R.string.recent),seeAll)
    val state=rememberLazyListState()
    LaunchedEffect(albums.firstOrNull()?.url) { state.scrollToItem(0) }
    LazyRow(state=state,contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        items(albums.take(10),key={it.url}) { album ->
            AlbumTile(album,open)
        }
    }
}

@Composable
fun RecentPage(albums:List<Album>, state:LazyListState, open:(Album)->Unit, back:()->Unit) {
    Column(Modifier.statusBarsPadding()) {
        Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
            Action(Icons.AutoMirrored.Rounded.ArrowBack,stringResource(R.string.back),act=back)
            Label(stringResource(R.string.recent),22)
        }
        LazyColumn(state=state,contentPadding=PaddingValues(vertical=6.dp)) {
            items(albums,key={it.url}) { album -> AlbumLine(album,null,open) }
        }
    }
}

@Composable
fun HistorySettings(options:SharedPreferences) {
    if(rememberRecent(options).isEmpty()) return
    var confirm by remember { mutableStateOf(false) }
    HorizontalDivider(Modifier.padding(vertical=16.dp),color=panel)
    Label(stringResource(R.string.recent),18)
    Hint(R.string.history_hint)
    TextButton(onClick={confirm=true}) { Text(stringResource(R.string.clear_history)) }
    val localizedStrings=LocalResources.current
    if(confirm) AlertDialog(onDismissRequest={confirm=false},
        title={Text(localizedStrings.getString(R.string.clear_history))},text={Text(localizedStrings.getString(R.string.clear_hint))},
        confirmButton={TextButton(onClick={options.edit().remove(HISTORY).remove(ALBUM_HISTORY).apply();confirm=false}) {
            Text(localizedStrings.getString(R.string.clear))
        }},
        dismissButton={TextButton(onClick={confirm=false}) { Text(localizedStrings.getString(R.string.cancel)) }})
}
