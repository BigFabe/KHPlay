package de.khplay

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.sp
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
    val backdrop = if (album != null && accountPage == null) {
        Modifier.background(Brush.verticalGradient(listOf(accent.copy(alpha = .15f), Color.Transparent)))
    } else Modifier
    Column(Modifier.fillMaxSize().background(bg).then(backdrop).navigationBarsPadding().imePadding()) {
        val browsing = tab==0 && !showRecent && album==null && accountPage==null
        val insets = if (browsing) Modifier.background(if (home) LocalLake.current.sky else bg)
            .statusBarsPadding().background(bg) else Modifier
        LibraryContent(Modifier.weight(1f), overlay = {
            if (browsing) {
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
            if(player!=null && current!=null && accountPage==null) {
                Row(Modifier.padding(horizontal=10.dp,vertical=4.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(bg).background(Brush.horizontalGradient(listOf(panel,accent.copy(alpha=.17f))))
                    .border(1.dp,accent.copy(alpha=.16f),RoundedCornerShape(20.dp)).clickable { expanded=true }.padding(9.dp),verticalAlignment=Alignment.CenterVertically) {
                    Cover(current.album,Modifier.size(48.dp).albumClick { openAlbum(current.album) })
                    Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
                        Label(current.name,15)
                        Label(if(player.playerError!=null) stringResource(R.string.error_play) else current.album.name,13,false,accent)
                    }
                    PlayButton(active,::toggle)
                    Action(Icons.Rounded.SkipNext,stringResource(R.string.next)) { player.seekToNextMediaItem() }
                }
            }
        }) {
            Box(Modifier.fillMaxSize().then(insets)) {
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
                    tab==0 -> LazyColumn(state=homeState, contentPadding=PaddingValues(bottom=LocalOverlayBottom.current)) {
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
                                        Column(Modifier.width(138.dp).clip(RoundedCornerShape(14.dp)).albumClick { openAlbum(a) }) {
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
                            if(loading) LoadingBar(Modifier.padding(horizontal=20.dp))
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
                    tab==3 -> SettingsPage(options) { AccountSettings(online!=null || prefs.getBoolean("account",false),pending!=null,{ accountPage=LOGIN },::signOut) }
                    else -> FavoritesPage(options,online,favoriteInfo,checking,changing,syncFailed,guest,::sync,
                        { accountPage=LOGIN },::openAlbum) {
                        if(checking && favoritesVisible) Lookup(FAVORITES,indicator=false,onFailure=::syncError,onDocument=::receiveFavorites)
                    }
                }
            }
        }
        if(accountPage==null) LibraryNavigation(tab) { index ->
            tab=index
            history.clear()
            showRecent=false
            discovery.detail=null
            if(index==2 && syncFailed) checking=true
        }
    }
    preview?.let { (songs,startIndex) ->
        MixTracks(songs,startIndex,shuffled,dismiss={preview=null}) { index ->
            preview=null
            play(songs,index)
        }
    }
    if (expanded && player!=null && current!=null) {
        FullPlayer(current,player,active,liked(current.album),heartBusy(current.album),::toggle,{favorite(current.album)},{expanded=false},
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

// Scroll behind the mini player, reserving its measured height only at the end of each list.
internal val LocalOverlayBottom = compositionLocalOf { 0.dp }

@Composable
private fun LibraryContent(modifier: Modifier, overlay: @Composable ColumnScope.() -> Unit,
    content: @Composable () -> Unit) {
    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = LocalContentColor.current,
        contentWindowInsets = WindowInsets(0),
        bottomBar = { Column(content = overlay) }
    ) { padding ->
        CompositionLocalProvider(LocalOverlayBottom provides padding.calculateBottomPadding(), content = content)
    }
}

@Composable fun Heading(text:String) = Label(text,22,mod=Modifier.padding(start=21.dp,top=18.dp,bottom=13.dp))
@Composable fun SongRow(song:Song,current:Boolean,open:()->Unit,play:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=play).padding(start=20.dp,end=10.dp,top=7.dp,bottom=7.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Cover(song.album,Modifier.size(52.dp).albumClick(open))
        Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
            Label(song.name,16,color=if(current) accent else cream,lines=Int.MAX_VALUE)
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
@Composable
private fun LibraryNavigation(tab: Int, select: (Int) -> Unit) {
    val labels = listOf(R.string.discover, R.string.search, R.string.favorites, R.string.settings)
        .map { stringResource(it) }
    val icons = listOf(Icons.Rounded.AutoAwesome, Icons.Rounded.Search, Icons.Rounded.Favorite, Icons.Rounded.Settings)
    val style = LocalTextStyle.current.copy(
        fontSize = 12.sp, lineHeight = 15.sp, fontFamily = typeface, fontWeight = titleWeight,
        hyphens = Hyphens.Auto, localeList = LocaleList(LocalResources.current.configuration.locales.toLanguageTags())
    )
    val measure = rememberTextMeasurer()
    val widths = with(LocalDensity.current) { labels.map { measure.measure(it, style).size.width.toDp() } }
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val stacked = widths.max() + 6.dp > maxWidth / labels.size
        // Align both rows to the same columns, leaving room for the longer label on either side.
        val weights = if (stacked) listOf(maxOf(widths[0], widths[2]), maxOf(widths[1], widths[3]))
            .map { (it + 46.dp).value } else listOf(1f, 1f)
        Column {
            for (row in labels.indices.chunked(if (stacked) 2 else 4)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    for (index in row) {
                        val selected = tab == index
                        val color = if (selected) accent else quiet
                        val interactions = remember { MutableInteractionSource() }
                        val item = Modifier.weight(weights[index % 2])
                            .selectable(selected, interactionSource = interactions, indication = null,
                                role = Role.Tab) { select(index) }
                        val highlight = if (selected) accent.copy(alpha = .15f) else Color.Transparent
                        val pill = Modifier.clip(CircleShape).background(highlight)
                            .indication(interactions, ripple())
                        if (stacked) {
                            Row(item.heightIn(min = 48.dp).padding(4.dp).then(pill)
                                .padding(horizontal = 5.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(icons[index], null, Modifier.size(22.dp), color)
                                Text(labels[index], color = color, style = style)
                            }
                        } else {
                            Column(item.heightIn(min = 68.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center) {
                                Box(Modifier.size(54.dp,32.dp).then(pill),
                                    contentAlignment = Alignment.Center) {
                                    Icon(icons[index], null, Modifier.size(24.dp), color)
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(labels[index], color = color, style = style)
                            }
                        }
                    }
                }
            }
        }
    }
}

fun clock(ms:Long) = "%d:%02d".format(ms/60000,ms/1000%60)
