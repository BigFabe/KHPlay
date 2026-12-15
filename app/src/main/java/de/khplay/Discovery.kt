package de.khplay

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.jsoup.nodes.Document
import java.util.concurrent.TimeUnit

enum class Feed(val path: String, val title: Int) {
    Latest("/", R.string.new_albums),
    HalfYear("/last-6-months-top-100", R.string.six_months),
    NewCharts("/top-100-newly-added", R.string.new_charts)
}

fun parseFeed(doc: Document, feed: Feed): List<Album> {
    val parsed = parseAlbums(doc)
    // Keep KHInsider's order. An incomplete chart would give misleading ranks.
    return if (feed == Feed.Latest || parsed.size == 100) parsed else emptyList()
}

@Stable
class Discovery(context: Context, private val recovering: Boolean) {
    private val cache = context.getSharedPreferences("discovery", Context.MODE_PRIVATE)
    val entries = mutableStateMapOf<Feed, List<Album>>()
    private val refresh = mutableStateMapOf<Feed, Boolean>()
    val errors = mutableStateMapOf<Feed, Boolean>()
    var chart by mutableStateOf(Feed.HalfYear)
    var detail by mutableStateOf<Feed?>(null)
    val detailState = LazyListState()
    val carousel = LazyListState()

    fun reload(feed: Feed) {
        errors.remove(feed)
        refresh[feed] = true
    }

    suspend fun prepare(feed: Feed) {
        if (entries[feed] == null) {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val data = JSONArray(cache.getString(feed.name,"[]"))
                    List(data.length()) { i ->
                        data.getJSONArray(i).run { Album(getString(0), getString(1).albumUrl(), cover=getString(2)) }
                    }
                }.getOrDefault(emptyList())
            }
            if (saved.isNotEmpty()) entries[feed] = saved
        }
        val age = System.currentTimeMillis() - cache.getLong(feed.name + "_at",0)
        if (entries[feed].isNullOrEmpty() || age !in 0 until TimeUnit.HOURS.toMillis(1)) {
            if (recovering && !requested(feed)) errors[feed] = true else reload(feed)
        }
    }

    fun failed(feed:Feed) { errors[feed]=true; refresh.remove(feed) }

    fun requested(feed: Feed) = refresh[feed] == true

    suspend fun receive(feed: Feed, doc: Document) {
        val albums = withContext(Dispatchers.Default) { parseFeed(doc, feed) }
        if (albums.isEmpty()) {
            errors[feed] = true
        } else {
            entries[feed] = albums
            withContext(Dispatchers.IO) {
                val data = JSONArray()
                albums.forEach { data.put(JSONArray(listOf(it.name, it.url, it.cover))) }
                cache.edit().putString(feed.name,data.toString())
                    .putLong(feed.name+"_at",System.currentTimeMillis()).apply()
            }
        }
        refresh.remove(feed)
    }
}

@Composable
fun FeedLoader(state: Discovery) {
    val requested = state.detail?.let { listOf(it) } ?: listOf(Feed.Latest,state.chart)
    LaunchedEffect(requested) {
        while (true) {
            requested.forEach { state.prepare(it) }
            delay(TimeUnit.HOURS.toMillis(1))
        }
    }
    val feed = requested.firstOrNull(state::requested) ?: return
    val scope = rememberCoroutineScope()
    key(feed) {
        Lookup(BASE + feed.path, catalogList=true, onFailure={
            state.failed(feed)
        }) { doc ->
            scope.launch { state.receive(feed,doc) }
        }
    }
}

@Composable
fun FeedHeader(text:String, open:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(start=20.dp,end=12.dp,top=10.dp,bottom=4.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Label(text,22,mod=Modifier.weight(1f))
        TextButton(onClick=open) {
            Label(stringResource(R.string.see_all),15,color=accent)
            Icon(Icons.Rounded.ChevronRight,null,Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ChartTabs(state:Discovery) {
    Row(Modifier.padding(horizontal=20.dp,vertical=5.dp).fillMaxWidth()
        .clip(RoundedCornerShape(18.dp)).background(panel)) {
        listOf(Feed.HalfYear,Feed.NewCharts).forEach { feed ->
            val selected = state.chart == feed
            Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                .background(if(selected) accent else panel).clickable { state.chart=feed }
                .padding(vertical=11.dp),contentAlignment=Alignment.Center) {
                Label(stringResource(feed.title),14,color=if(selected) bg else cream)
            }
        }
    }
}

@Composable
internal fun AlbumLine(album:Album, rank:Int?, select:(Album)->Unit) {
    Row(Modifier.fillMaxWidth().albumClick { select(album) }.padding(horizontal=20.dp,vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically) {
        if(rank!=null) Label(rank.toString(),17,false,accent,mod=Modifier.width(numberColumnWidth(100,17)))
        Cover(album,Modifier.size(62.dp))
        Spacer(Modifier.width(14.dp))
        Label(album.name,16,lines=3,mod=Modifier.weight(1f))
        Icon(Icons.Rounded.ChevronRight,null,tint=quiet)
    }
}

@Composable
private fun FeedStatus(state:Discovery,feed:Feed) {
    if(state.errors[feed]==true) {
        TextButton(onClick={state.reload(feed)},modifier=Modifier.padding(horizontal=12.dp)) {
            Text(stringResource(R.string.retry_list))
        }
    } else if(state.entries[feed].isNullOrEmpty()) {
        Box(Modifier.fillMaxWidth().height(100.dp),contentAlignment=Alignment.Center) {
            CircularProgressIndicator(Modifier.size(26.dp),strokeWidth=2.dp)
        }
    }
}

@Composable
internal fun AlbumTile(a: Album, select: (Album) -> Unit) {
    Column(Modifier.width(134.dp).clip(RoundedCornerShape(14.dp)).albumClick { select(a) }) {
        Cover(a,Modifier.size(134.dp))
        Spacer(Modifier.height(8.dp))
        Label(a.name,15,lines=2)
    }
}

fun LazyListScope.discoveryRows(state:Discovery, open:(Feed)->Unit, select:(Album)->Unit) {
    item("new") {
        FeedHeader(stringResource(R.string.new_albums)) { open(Feed.Latest) }
        FeedStatus(state,Feed.Latest)
        LazyRow(state=state.carousel,contentPadding=PaddingValues(horizontal=20.dp),
            horizontalArrangement=Arrangement.spacedBy(14.dp)) {
            items(state.entries[Feed.Latest].orEmpty().take(15), key={it.url}) { a ->
                AlbumTile(a,select)
            }
        }
    }
    item("charts") {
        FeedHeader("Top 100") { open(state.chart) }
        ChartTabs(state)
        FeedStatus(state,state.chart)
    }
    itemsIndexed(state.entries[state.chart].orEmpty().take(5)) { i, a -> AlbumLine(a,i+1,select) }
}

@Composable
fun FeedPage(state:Discovery,feed:Feed,select:(Album)->Unit) {
    Column {
        Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
            Action(Icons.AutoMirrored.Rounded.ArrowBack,stringResource(R.string.back)) { state.detail=null }
            Column(Modifier.weight(1f)) {
                if(feed!=Feed.Latest) Label("Top 100",13,color=accent)
                Label(stringResource(feed.title),21)
            }
            Action(Icons.Rounded.Refresh,stringResource(R.string.refresh)) { state.reload(feed) }
        }
        FeedStatus(state,feed)
        LazyColumn(state=state.detailState, contentPadding=PaddingValues(bottom=LocalOverlayBottom.current)) {
            itemsIndexed(state.entries[feed].orEmpty(),key={_,a->a.url}) { i,a ->
                AlbumLine(a,if(feed==Feed.Latest) null else i+1,select)
            }
        }
    }
}
