package de.khplay

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jsoup.nodes.Document
import kotlin.math.sin

data class AlbumDetails(
    val album:Album,
    val songs:List<Song>,
    val related:List<Album>,
    val year:String=""
)

fun parseDetails(doc:Document, album:Album):AlbumDetails {
    val root=doc.selectFirst("#pageContent") ?: doc
    val name=root.selectFirst("h2")?.text()?.takeIf { it.isNotBlank() } ?: album.name
    val year=Regex("""Year:\s*(\d{4})""").find(root.select("p").take(4).joinToString(" ") { it.text() })
        ?.groupValues?.get(1).orEmpty()
    val detailed=album.withCoverFrom(doc).copy(name=name)
    val related=root.select(".related-albums a[href]").mapNotNull { link ->
        val url=link.absUrl("href").albumUrl()
        val title=link.text().trim()
        if(!url.startsWith("$BASE/game-soundtracks/album/") || url==album.url ||
            title.isBlank() || url.removePrefix("$BASE/game-soundtracks/album/").contains('/')) return@mapNotNull null
        Album(title,url,cover=link.selectFirst("img")?.absUrl("src").orEmpty())
    }.distinctBy { it.url }
    return AlbumDetails(detailed,parseSongs(doc,detailed),related,year)
}

class AlbumScreen(val album: Album) {
    val list = LazyListState()
    var recommendations by mutableStateOf(false)
}

@Composable
private fun Equalizer(playing:Boolean) {
    val color=accent
    val phase = if (playing) {
        val loop=rememberInfiniteTransition()
        loop.animateFloat(0f,6.283185f,infiniteRepeatable(tween(1000,easing=LinearEasing)))
    } else null
    Row(Modifier.size(21.dp),horizontalArrangement=Arrangement.spacedBy(2.dp),verticalAlignment=Alignment.CenterVertically) {
        repeat(4) { i ->
            Box(Modifier.size(3.dp,18.dp).graphicsLayer {
                scaleY = (11 + 7 * sin((phase?.value ?: 0f) + i * 1.9f)) / 18f
            }.background(color,CircleShape))
        }
    }
}

@Composable
private fun NumberedTrack(index:Int,numberWidth:Dp,song:Song,current:Boolean,playing:Boolean,play:()->Unit) {
    Row(Modifier.padding(horizontal=12.dp).fillMaxWidth().clip(RoundedCornerShape(15.dp))
        .background(if(current) panel else Color.Transparent).clickable(onClick=play)
        .padding(horizontal=10.dp).heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.width(numberWidth)) {
            if(current) Equalizer(playing) else Label((index+1).toString().padStart(2,'0'),14,false,quiet)
        }
        Label(song.name,16,true,if(current) accent else cream,Int.MAX_VALUE,Modifier.weight(1f).padding(vertical=9.dp))
        Spacer(Modifier.width(12.dp))
        Label(song.time,14,false,if(current) accent else quiet)
    }
}

@Composable
private fun RelatedAlbum(a:Album,open:(Album)->Unit) {
    Column(Modifier.width(140.dp).clip(RoundedCornerShape(16.dp)).albumClick { open(a) }) {
        Cover(a,Modifier.size(140.dp))
        Spacer(Modifier.height(9.dp))
        Label(a.name,15,lines=3)
    }
}

@Composable
fun AlbumPage(screen:AlbumScreen, details:AlbumDetails?, current:Song?,
              playing:Boolean, liked:Boolean?, busy:Boolean, shuffled:Boolean,
              back:()->Unit, favorite:()->Unit, toggleShuffle:()->Unit, toggle:()->Unit,
              play:(List<Song>,Int)->Unit, start:(List<Song>)->Unit, open:(Album)->Unit, loaded:(AlbumDetails)->Unit) {
    var refreshing by remember { mutableStateOf(false) }
    var refreshFailed by remember { mutableStateOf(false) }
    val album=details?.album ?: screen.album
    val songs=details?.songs.orEmpty()
    val others=details?.related.orEmpty()
    val active=current?.album?.url==album.url
    val length=remember(songs) { songs.sumOf { it.seconds() ?: 0 } }
    val numberWidth = numberColumnWidth(songs.size,14)
    val tint=accent
    val scrolled by remember(screen) { derivedStateOf { screen.list.firstVisibleItemIndex>0 } }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
        tint.copy(alpha=.15f),Color.Transparent),endY=1100f)).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
            Action(Icons.AutoMirrored.Rounded.ArrowBack,stringResource(R.string.back),act=back)
            Spacer(Modifier.width(48.dp))
            Text(if(scrolled) album.name else stringResource(R.string.album),
                modifier=Modifier.weight(1f),fontFamily=typeface,fontWeight=FontWeight.Black,
                fontSize=14.sp,maxLines=if(scrolled) 2 else 1,overflow=TextOverflow.Ellipsis,
                textAlign=TextAlign.Center,color=if(scrolled) cream else accent)
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (refreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else if (songs.isNotEmpty()) {
                    Action(Icons.Rounded.Refresh, stringResource(R.string.retry_album)) { refreshing = true }
                }
            }
            AlbumHeart(liked,busy,favorite)
        }
        if (details == null || refreshing) {
            Lookup(album.url, catalogList = true, indicator = false, forceReload = refreshing) {
                val result = parseDetails(it, album)
                refreshFailed = result.songs.isEmpty()
                if (!refreshFailed || songs.isEmpty()) loaded(result)
                refreshing = false
            }
        } else if (songs.isEmpty() || refreshFailed) {
            TextButton(onClick = { refreshing = true }) { Text(stringResource(R.string.retry_album)) }
        }
        LazyColumn(state=screen.list,contentPadding=PaddingValues(bottom=18.dp)) {
            item("cover") {
                Column(Modifier.fillMaxWidth().padding(horizontal=22.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    val art = Modifier.padding(top=6.dp,bottom=18.dp).size(174.dp)
                        .shadow(17.dp,RoundedCornerShape(17.dp)).clip(RoundedCornerShape(17.dp))
                    if (details == null) {
                        Box(art.background(panel), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    } else Cover(album, art)
                    Text(album.name,fontFamily=typeface,fontWeight=FontWeight.Black,color=cream,
                        fontSize=23.sp,lineHeight=27.sp,textAlign=TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    val info=listOfNotNull(details?.year?.takeIf { it.isNotBlank() },
                        if(songs.isNotEmpty()) trackCount(songs.size) else null,
                        if(length>0) stringResource(R.string.minutes,(length+30)/60) else null)
                    Label(info.joinToString("  ·  "),14,false,quiet,lines=3)
                    Row(Modifier.padding(vertical=16.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        val isPlaying=active && playing
                        val presses = remember { MutableInteractionSource() }
                        Button(interactionSource=presses,onClick={
                            if(active) toggle() else start(songs)
                        },enabled=songs.isNotEmpty(),modifier=Modifier.weight(1f).heightIn(min=48.dp).pressScale(presses)) {
                            Icon(if(isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,null)
                            Spacer(Modifier.width(6.dp))
                            Label(if(isPlaying) "Pause" else stringResource(R.string.play),16,color=bg)
                        }
                        Action(Icons.Rounded.Shuffle,stringResource(if(shuffled) R.string.shuffle_off else R.string.shuffle_on),
                            Modifier.size(48.dp).background(if(shuffled) accent else panel,CircleShape),
                            if(shuffled) bg else quiet,act=toggleShuffle)
                    }
                }
            }
            if(others.isNotEmpty()) item("sections") {
                Row(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,bottom=9.dp).height(IntrinsicSize.Min)) {
                    listOf(R.string.tracks,R.string.related).forEachIndexed { index,id ->
                        val selected=screen.recommendations==(index==1)
                        Column(Modifier.weight(1f).fillMaxHeight().clickable { screen.recommendations=index==1 },
                            horizontalAlignment=Alignment.CenterHorizontally) {
                            Box(Modifier.weight(1f).padding(vertical=10.dp),contentAlignment=Alignment.Center) {
                                Text(stringResource(id), fontSize=16.sp, lineHeight=20.sp, fontFamily=typeface,
                                    fontWeight=titleWeight, textAlign=TextAlign.Center, color=if(selected) accent else quiet)
                            }
                            HorizontalDivider(thickness=2.dp,color=if(selected) accent else panel)
                        }
                    }
                }
            }
            if(screen.recommendations && others.isNotEmpty()) {
                items(others.chunked(2)) { pair ->
                    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=10.dp),
                        horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                        pair.forEach { a ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).albumClick { open(a) }) {
                                Cover(a,Modifier.fillMaxWidth().aspectRatio(1f))
                                Label(a.name,15,lines=3,mod=Modifier.padding(top=8.dp))
                            }
                        }
                        if(pair.size==1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                itemsIndexed(songs) { i,s ->
                    NumberedTrack(i,numberWidth,s,current?.url==s.url,playing) { play(songs,i) }
                }
                if(others.isNotEmpty()) item("related") {
                    Heading(stringResource(R.string.related_title))
                    LazyRow(contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                        items(others) { RelatedAlbum(it,open) }
                    }
                }
            }
        }
    }
}
