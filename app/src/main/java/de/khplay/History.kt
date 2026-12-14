package de.khplay

import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import org.json.JSONArray

private const val HISTORY="recent_songs"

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
        val recent=recentWith(readRecent(prefs),Song.decode(id))
        prefs.edit().putString(HISTORY,JSONArray(recent.map { it.encode() }).toString()).apply()
    }
}

@Composable
fun rememberRecent(prefs:SharedPreferences):List<Song> {
    var recent by remember { mutableStateOf(readRecent(prefs)) }
    DisposableEffect(prefs) {
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
            if(key==HISTORY) recent=readRecent(prefs)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return recent
}

@Composable
private fun RecentTrack(song:Song, modifier:Modifier, open:(Album)->Unit, play:()->Unit) {
    Row(modifier.clip(RoundedCornerShape(18.dp)).background(panel)
        .clickable(onClick=play).padding(9.dp),verticalAlignment=Alignment.CenterVertically) {
        Cover(song.album,Modifier.size(54.dp).clickable(onClickLabel=stringResource(R.string.open_album)) { open(song.album) })
        Column(Modifier.weight(1f).padding(horizontal=11.dp)) {
            Label(song.name,15,lines=2)
            Label(song.album.name,13,false,quiet)
        }
        Label(song.time,12,false,quiet)
    }
}

@Composable
fun RecentRow(songs:List<Song>, play:(List<Song>,Int)->Unit, open:(Album)->Unit, seeAll:()->Unit) {
    FeedHeader(stringResource(R.string.recent),seeAll)
    val state=rememberLazyListState()
    LaunchedEffect(songs.firstOrNull()?.url) { state.scrollToItem(0) }
    LazyRow(state=state,contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        itemsIndexed(songs.take(10),key={_,song->song.url}) { index,song ->
            RecentTrack(song,Modifier.width(278.dp),open) { play(songs,index) }
        }
    }
}

@Composable
fun RecentPage(songs:List<Song>, state:LazyListState, play:(List<Song>,Int)->Unit, open:(Album)->Unit, back:()->Unit) {
    Column(Modifier.statusBarsPadding()) {
        Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
            Action(Icons.AutoMirrored.Rounded.ArrowBack,stringResource(R.string.back),act=back)
            Label(stringResource(R.string.recent),22)
        }
        LazyColumn(state=state,contentPadding=PaddingValues(horizontal=18.dp,vertical=6.dp),
            verticalArrangement=Arrangement.spacedBy(10.dp)) {
            itemsIndexed(songs,key={_,song->song.url}) { index,song ->
                RecentTrack(song,Modifier.fillMaxWidth(),open) { play(songs,index) }
            }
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
        confirmButton={TextButton(onClick={options.edit().remove(HISTORY).apply();confirm=false}) {
            Text(localizedStrings.getString(R.string.clear))
        }},
        dismissButton={TextButton(onClick={confirm=false}) { Text(localizedStrings.getString(R.string.cancel)) }})
}
