package de.khplay

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.media3.common.*
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val report = (application as KHPlayApp).takeStartupReport()
        if (report != null) {
            showStartupReport(report) { startLibrary(recovering = true) }
        } else startLibrary(recovering = false)
    }

    private fun startLibrary(recovering: Boolean) {
        enableEdgeToEdge(statusBarStyle=androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            val connection = remember { PlayerConnection(this) }
            DisposableEffect(connection) {
                if (Playback.running) connection.connect()
                onDispose { connection.release() }
            }
            AppLanguage { World { scene -> Library(connection,scene,recovering) } }
        }
    }
}

@Composable fun Library(connection:PlayerConnection,scene:Scene,recovering:Boolean) {
    val player=connection.player
    val context=LocalContext.current
    val resources=LocalResources.current
    val prefs=remember { context.getSharedPreferences("hearts",0) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val options = remember { context.getSharedPreferences(OPTIONS,0) }
    val recent=rememberRecent(options)
    val recentAlbums=rememberRecentAlbums(options)
    var showRecent by rememberSaveable { mutableStateOf(false) }
    val recentState=rememberLazyListState()
    val history=remember { mutableStateListOf<AlbumScreen>() }
    val screen=history.lastOrNull()
    val album=screen?.album
    fun backAlbum() { if(history.isNotEmpty()) history.removeAt(history.lastIndex) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(player) {
        val listener=object : Player.Listener {
            override fun onEvents(player:Player,events:Player.Events) { revision++ }
        }
        player?.addListener(listener)
        onDispose { player?.removeListener(listener) }
    }
    val current=remember(player,revision) { player?.currentMediaItem?.mediaId?.let { Song.decode(it) } }
    val active=player!=null && player.playWhenReady && player.playbackState!=Player.STATE_ENDED && player.playerError==null
    fun play(songs:List<Song>,index:Int=0) {
        connection.connect { controller ->
            controller.setMediaItems(songs.map { it.item(options.getBoolean(MP3,false)) },index,0)
            controller.prepare()
            controller.play()
        }
    }
    var preferredShuffle by remember { mutableStateOf(options.getBoolean(SHUFFLE,false)) }
    val shuffled=player?.shuffleModeEnabled ?: preferredShuffle
    fun start(songs:List<Song>) {
        val index=automaticStart(songs,options.getInt(MIN_SECONDS,0),shuffled)
        if(index==null) android.widget.Toast.makeText(context,resources.getString(R.string.all_short),android.widget.Toast.LENGTH_LONG).show()
        else play(songs,index)
    }
    fun toggle() {
        if(player==null) return
        if(active) player.pause() else {
            if(player.playbackState==Player.STATE_ENDED) player.seekToDefaultPosition(0)
            if(player.playbackState==Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }
    val search=remember { SearchState(options) }
    val searchGrid=androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val albumCache = remember { AlbumCache(context.cacheDir) }
    val cacheScope = rememberCoroutineScope()
    val albums=remember { mutableStateMapOf<String,AlbumDetails>() }
    val discovery=remember { Discovery(context,recovering) }
    val homeState=rememberLazyListState()
    var accountPage by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(prefs.getBoolean("account",false)) }
    var online by remember { mutableStateOf<List<Album>?>(null) }
    var favoriteInfo by remember { mutableStateOf<Map<String,FavoriteInfo>>(emptyMap()) }
    val changes = remember { FavoriteChanges() }
    val pending = changes.pending
    val changing = pending != null && !checking
    fun heartBusy(a:Album) = (checking && pending == null) || changes.busy(a)
    var syncFailed by remember { mutableStateOf(false) }
    fun liked(a:Album) = if(syncFailed) null else online?.any { it.url==a.url }==true
    fun favorite(a:Album) {
        if(heartBusy(a)) return
        if(syncFailed) {
            expanded=false
            history.clear()
            tab=2
            checking=true
        } else if(online==null) {
            expanded=false
            accountPage=LOGIN
        } else {
            changes.enqueue(a, liked(a)!=true)
        }
    }
    var guest by remember { mutableStateOf(false) }
    fun sync() {
        accountPage=null
        history.clear()
        tab=2
        guest=false
        if(changing) return
        checking=true
    }
    fun signOut() {
        android.webkit.CookieManager.getInstance().removeAllCookies {
            android.webkit.CookieManager.getInstance().flush()
        }
        syncFailed=false
        online=null
        favoriteInfo=emptyMap()
        prefs.edit().remove("account").remove(FAVORITE_ORDER).apply()
    }
    fun syncError() {
        checking=false
        syncFailed=true
        if(pending!=null) {
            android.widget.Toast.makeText(context,resources.getString(R.string.change_failed),android.widget.Toast.LENGTH_LONG).show()
            changes.clear()
        }
    }
    fun receiveFavorites(doc:org.jsoup.nodes.Document) {
        syncFailed=false
        checking=false
        val found=parseAlbums(doc)
        favoriteInfo=parseFavoriteInfo(doc,System.currentTimeMillis()/1000)
        guest=doc.selectFirst("[data-member=member]")==null && found.isEmpty()
        val previous = prefs.getString(FAVORITE_ORDER, null)?.lines().orEmpty()
        online = if (guest) null else mergeFavoriteOrder(found, favoriteInfo, previous)
        prefs.edit().putBoolean("account", !guest)
            .putString(FAVORITE_ORDER, online?.joinToString("\n") { it.url }).apply()
        pending?.let { (a,add) ->
            val message=when {
                guest -> resources.getString(R.string.sign_again)
                liked(a)!=add -> resources.getString(R.string.change_failed)
                add -> resources.getString(R.string.added)
                else -> resources.getString(R.string.removed)
            }
            android.widget.Toast.makeText(context,message,android.widget.Toast.LENGTH_SHORT).show()
        }
        if(guest) changes.clear() else changes.confirmed()
    }
    val favoritesVisible=tab==2 && album==null && accountPage==null && !expanded
    fun openAlbum(a:Album) {
        if(album?.url!=a.url) history.add(AlbumScreen(a))
        else screen.recommendations=false
        expanded=false
    }
    fun shuffle() {
        preferredShuffle = !shuffled
        options.edit().putBoolean(SHUFFLE,preferredShuffle).apply()
        player?.shuffleModeEnabled = preferredShuffle
    }
    BackHandler(showRecent || discovery.detail!=null || expanded || accountPage!=null || album!=null || tab!=0) {
        when { expanded -> expanded=false; accountPage!=null -> accountPage=null; album!=null -> backAlbum(); showRecent -> showRecent=false; discovery.detail!=null -> discovery.detail=null; else -> tab=0 }
    }
    val home = tab==0 && !showRecent && discovery.detail==null && album==null && accountPage==null
    val recommendations = remember { Recommendations(context) }
    val seed = recommendations.rememberSeed(scene)
    val samples = recommendations.samples
    val feeds = discovery.entries.toMap()
    // Freeze the listening context while browsing. Starting a song must not reorder the row.
    val listening = remember(seed,home) { recent }
    val minimum = remember(home) { options.getInt(MIN_SECONDS,0) }
    val suggestions = remember(online,listening,feeds,samples,seed) {
        suggestedAlbums(online.orEmpty(),listening,feeds,samples,seed)
    }
    val mix = remember(suggestions,samples,listening,seed,minimum) {
        val fresh = listeningMix(suggestions,samples,listening,seed,minimum)
        if (fresh.isNotEmpty()) fresh else {
            // While loading a new selection, reuse catalog samples and then device history.
            val publicUrls = feeds.values.flatten().map { it.url }.toSet()
            val cached = samples.values.map { it.album }.filter { it.url in publicUrls }
            listeningMix(cached,samples,listening,seed,minimum).ifEmpty { listening }
        }
    }
    // Pick the first track once so shuffle cannot change it between preview and play.
    val playable = remember(mix,minimum) { mix.filter { it.eligible(minimum) } }
    val first = remember(playable,shuffled) { automaticStart(playable,0,shuffled) }
    var preview by remember { mutableStateOf<Pair<List<Song>,Int>?>(null) }
    var failures by remember(seed) { mutableStateOf(emptySet<String>()) }
    val loadingFeeds = discovery.requested(Feed.Latest) || discovery.requested(discovery.chart)
    val canLoad = recommendations.ready && (!recovering || recommendations.revision>0)
    val next = if (canLoad && failures.size<2 && suggestions.count { it.url in samples }<5)
        suggestions.firstOrNull { it.url !in samples && it.url !in failures } else null
    val loading = !recommendations.ready || loadingFeeds || next!=null
    fun remix() {
        if(feeds.values.all { it.isEmpty() }) {
            discovery.reload(Feed.Latest)
            discovery.reload(discovery.chart)
        }
        recommendations.remix()
    }
    fun restored(details: AlbumDetails) {
        albums[details.album.url]=details
        recommendations.add(details)
    }
    fun received(details: AlbumDetails) {
        restored(details)
        cacheScope.launch(Dispatchers.IO) { albumCache.store(details) }
    }
    Column(Modifier.fillMaxSize().background(bg).navigationBarsPadding().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                accountPage!=null -> AccountPage(accountPage!!,{accountPage=null},::sync)
                screen!=null -> key(screen) {
                    val selected=screen.album
                    val details = albums[selected.url]
                    var checked by remember { mutableStateOf(details != null) }
                    if (!checked) LaunchedEffect(selected.url) {
                        val cached = withContext(Dispatchers.IO) { albumCache.read(selected.url) }
                        if (cached != null && selected.url !in albums) restored(cached)
                        checked = true
                    }
                    if (checked || details != null) AlbumPage(screen,details,current,active,
                        liked(selected),heartBusy(selected),shuffled,
                        ::backAlbum,{favorite(selected)},::shuffle,::toggle,::play,::start,::openAlbum,
                        ::received)
                }
                tab==0 && discovery.detail!=null -> FeedPage(discovery,discovery.detail!!,::openAlbum)
                tab==0 && showRecent -> RecentPage(recentAlbums,recentState,::openAlbum) { showRecent=false }
                tab==0 -> LazyColumn(Modifier.background(LocalLake.current.sky).statusBarsPadding().background(bg),state=homeState) {
                    item {
                        Hero(first?.let { playable[it] },playable.size,shuffled,loading,mix.isNotEmpty(),
                            retry=::remix,play={ if(first!=null) play(playable,first) },
                            tracks={if(first!=null) preview=playable to first},random={start(mix.shuffled())})
                    }
                    if(recentAlbums.isNotEmpty()) item("history") {
                        RecentRow(recentAlbums,::openAlbum) {
                            recentState.requestScrollToItem(0)
                            showRecent=true
                        }
                    }
                    discoveryRows(discovery, {
                        discovery.detailState.requestScrollToItem(0)
                        discovery.detail=it
                    }, ::openAlbum)
                    item("suggestions") {
                        Row(Modifier.fillMaxWidth().padding(start=20.dp,end=12.dp,top=10.dp,bottom=4.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Label("Soundtracks",22,mod=Modifier.weight(1f))
                            TextButton(onClick=::remix) {
                                Icon(Icons.Rounded.Refresh,null,Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Label(stringResource(R.string.remix),14,color=accent)
                            }
                        }
                        key(seed) {
                            LazyRow(contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                                items(suggestions,key={it.url}) { candidate ->
                                    val a = samples[candidate.url]?.album ?: candidate
                                    Column(Modifier.width(138.dp).clip(RoundedCornerShape(14.dp)).clickable { openAlbum(a) }) {
                                        Cover(a,Modifier.size(138.dp))
                                        Spacer(Modifier.height(9.dp))
                                        Label(a.name,15,lines=3)
                                    }
                                }
                            }
                        }
                    }
                    item("listen") {
                        Heading(stringResource(R.string.listen))
                        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal=20.dp))
                        else if(mix.isEmpty()) TextButton(onClick=::remix,modifier=Modifier.padding(horizontal=12.dp)) {
                            Text(stringResource(R.string.retry_list))
                        }
                    }
                    itemsIndexed(mix,key={_,song -> song.url}) { i,s ->
                        SongRow(s,current?.url==s.url,{openAlbum(s.album)}) { play(mix,i) }
                    }
                }
                tab==1 -> {
                    val typed=search.query.trim()
                    val local=remember(typed,suggestions,online,feeds,recent) {
                        if(typed.isEmpty()) emptyList() else
                            (online.orEmpty() + recent.map { it.album } + suggestions + feeds.values.flatten())
                                .filter { it.name.contains(typed,true) }.distinctBy { it.url }.take(30)
                    }
                    val familiar=remember(online,recent) { (online.orEmpty()+recent.map { it.album }).map { it.url }.toSet() }
                    val browse=remember(feeds,familiar,search.browseSeed) {
                        browseAlbums(feeds,recommendations.samples,familiar,search.browseSeed)
                    }
                    SearchPage(search,searchGrid,local,browse,::openAlbum,::received)
                }
                tab==3 -> SettingsPage(options) { AccountSettings(online!=null || prefs.getBoolean("account",false),pending!=null,{ accountPage=if(online==null) LOGIN else FAVORITES },::signOut) }
                else -> FavoritesPage(options,online,favoriteInfo,checking,changing,syncFailed,guest,::sync,
                    { accountPage=LOGIN },::openAlbum) {
                    if(checking && favoritesVisible) Lookup(FAVORITES,indicator=false,onFailure=::syncError,onDocument=::receiveFavorites)
                }
            }
            if(tab==0 && !showRecent && album==null && accountPage==null) {
                Column(Modifier.statusBarsPadding().background(bg)) {
                    FeedLoader(discovery)
                    if(home && next!=null && !loadingFeeds && !changing && !checking && !expanded) {
                        key(seed,next.url) {
                            var missing by remember { mutableStateOf(false) }
                            LaunchedEffect(next.url) {
                                val cached = albums[next.url] ?: withContext(Dispatchers.IO) { albumCache.read(next.url) }
                                if (cached != null && cached.songs.isNotEmpty()) restored(cached) else missing = true
                            }
                            if (missing) LoadSamples(next,recommendations.revision>0 && mix.isEmpty(),::received) {
                                failures=failures+next.url
                            }
                        }
                    }
                }
            }
        }
        if(player!=null && current!=null && accountPage==null) {
            Row(Modifier.padding(horizontal=10.dp,vertical=4.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(Brush.horizontalGradient(listOf(panel,accent.copy(alpha=.17f))))
                .border(1.dp,accent.copy(alpha=.16f),RoundedCornerShape(20.dp)).clickable { expanded=true }.padding(9.dp),verticalAlignment=Alignment.CenterVertically) {
                Cover(current.album,Modifier.size(48.dp).clickable { openAlbum(current.album) })
                Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
                    Label(current.name,15)
                    Label(if(player.playerError!=null) stringResource(R.string.error_play) else current.album.name,13,false,accent)
                }
                PlayButton(active,::toggle)
                Action(Icons.Rounded.SkipNext,stringResource(R.string.next)) { player.seekToNextMediaItem() }
            }
        }
        if(accountPage==null) Row(Modifier.fillMaxWidth().height(68.dp)) {
            listOf(Icons.Rounded.AutoAwesome,Icons.Rounded.Search,Icons.Rounded.Favorite,Icons.Rounded.Settings).forEachIndexed { index,icon ->
                val color=if(tab==index) accent else quiet
                Column(Modifier.weight(1f).fillMaxHeight().clickable { tab=index;history.clear();showRecent=false;discovery.detail=null
                    if(index==2 && syncFailed) checking=true },
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Box(Modifier.size(54.dp,32.dp)
                        .background(if(tab==index) accent.copy(alpha=.15f) else Color.Transparent,CircleShape),
                        contentAlignment=Alignment.Center) {
                        Icon(icon,null,Modifier.size(24.dp),color)
                    }
                    Spacer(Modifier.height(3.dp))
                    Label(listOf(stringResource(R.string.discover),stringResource(R.string.search),stringResource(R.string.favorites),stringResource(R.string.settings))[index],12,color=color)
                }
            }
        }
    }
    preview?.let { (songs,startIndex) ->
        MixTracks(songs,startIndex,shuffled,dismiss={preview=null}) { index ->
            preview=null
            play(songs,index)
        }
    }
    AnimatedVisibility(expanded && current!=null,enter=slideInVertically { it },exit=slideOutVertically { it }) {
        if(player!=null && current!=null) FullPlayer(current,player,active,liked(current.album),heartBusy(current.album),::toggle,{favorite(current.album)},{expanded=false},
            player.shuffleModeEnabled,::shuffle,{openAlbum(current.album)})
    }
    // Keep background account requests out of the full-screen layout.
    Box(Modifier.requiredSize(1.dp).alpha(0f)) {
        if(changing) pending.let { (a,add) ->
            ChangeFavorite(a,add) {
                checking=true
            }
        }
        if(checking && !favoritesVisible && (album!=null || expanded || pending!=null || (home && canLoad && !loadingFeeds))) {
            Lookup(FAVORITES, background=true, onFailure=::syncError, onDocument=::receiveFavorites)
        }
    }

}

@Composable fun Heading(text:String) = Label(text,22,mod=Modifier.padding(start=21.dp,top=18.dp,bottom=13.dp))
@Composable fun SongRow(song:Song,current:Boolean,open:()->Unit,play:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=play).padding(start=20.dp,end=10.dp,top=7.dp,bottom=7.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Cover(song.album,Modifier.size(52.dp).clickable(onClickLabel=stringResource(R.string.open_album),onClick=open))
        Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
            Label(song.name,16,color=if(current) accent else cream)
            Label(song.album.name,14,false,quiet)
        }
        Label(song.time,13,false,quiet)
        Spacer(Modifier.width(10.dp))
    }
}
@Composable fun AlbumHeart(loved:Boolean?,busy:Boolean,action:()->Unit) {
    if(busy) Box(Modifier.size(48.dp),contentAlignment=Alignment.Center) {
        CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp)
    } else if(loved==null) Action(Icons.Rounded.SyncProblem,stringResource(R.string.refresh_likes),act=action)
    else Action(if(loved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        if(loved) stringResource(R.string.remove_album) else stringResource(R.string.add_album),
        tint=if(loved) accent else quiet,size=25,act=action)
}
@Composable fun PlayButton(active:Boolean,action:()->Unit,big:Boolean=false) =
    Action(if(active) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,if(active) "Pause" else stringResource(R.string.play),
        Modifier.size(if(big) 72.dp else 44.dp).background(accent,CircleShape),bg,if(big) 40 else 27,action)

fun clock(ms:Long) = "%d:%02d".format(ms/60000,ms/1000%60)

@Composable fun FullPlayer(song:Song,p:Player,active:Boolean,loved:Boolean?,busy:Boolean,toggle:()->Unit,heart:()->Unit,close:()->Unit,
    shuffled:Boolean,shuffle:()->Unit,openAlbum:()->Unit) {
    var position by remember(song) { mutableLongStateOf(0) }
    var dragging by remember(song) { mutableStateOf<Float?>(null) }
    var duration by remember(song) { mutableLongStateOf(0) }
    var format by remember(song) { mutableStateOf("") }
    LaunchedEffect(song) {
        while(true) {
            position=p.currentPosition.coerceAtLeast(0)
            duration=p.duration.coerceAtLeast(0)
            format=p.currentTracks.groups.firstOrNull { it.isSelected && it.type==C.TRACK_TYPE_AUDIO }
                ?.getTrackFormat(0)?.sampleMimeType?.let { if(it=="audio/flac") "FLAC" else if(it=="audio/mpeg") "MP3" else it }.orEmpty()
            delay(350)
        }
    }
    Column(Modifier.fillMaxSize().playerLight().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal=26.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            Action(Icons.Rounded.KeyboardArrowDown,stringResource(R.string.minimize),act=close)
            Label(stringResource(R.string.now_playing),13,color=accent)
            AlbumHeart(loved,busy,heart)
        }
        PlayerArtwork(song.album,active)
        Spacer(Modifier.height(18.dp))
        Label(song.name,24,lines=2)
        Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick=openAlbum).padding(6.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Label(song.album.name,16,false,quiet,2,Modifier.weight(1f,fill=false))
            Icon(Icons.Rounded.ChevronRight,stringResource(R.string.open_album),tint=accent)
        }
        Spacer(Modifier.height(10.dp))
        Label(when {
            p.playerError!=null -> stringResource(R.string.stream_error)
            p.playbackState==Player.STATE_BUFFERING -> stringResource(R.string.connecting)
            else -> format
        },13,color=accent)
        Slider(dragging ?: position.toFloat(),{dragging=it},valueRange=0f..duration.coerceAtLeast(1).toFloat(),
            colors=SliderDefaults.colors(inactiveTrackColor=panel),
            onValueChangeFinished={dragging?.let { p.seekTo(it.toLong()) };dragging=null})
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Label(clock(dragging?.toLong() ?: position),14,false,quiet)
            Label(clock(duration),14,false,quiet)
        }
        Row(Modifier.fillMaxWidth().padding(vertical=18.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
            Action(Icons.Rounded.Shuffle,stringResource(if(shuffled) R.string.shuffle_off else R.string.shuffle_on),
                Modifier.background(if(shuffled) panel else androidx.compose.ui.graphics.Color.Transparent,CircleShape),
                tint=if(shuffled) accent else quiet,act=shuffle)
            Action(Icons.Rounded.SkipPrevious,stringResource(R.string.back),size=36) { p.seekToPrevious() }
            PlayButton(active,toggle,true)
            Action(Icons.Rounded.SkipNext,stringResource(R.string.next),size=36) { p.seekToNextMediaItem() }
            Action(Icons.AutoMirrored.Rounded.QueueMusic,stringResource(R.string.open_album),tint=accent,act=openAlbum)
        }
    }
}
