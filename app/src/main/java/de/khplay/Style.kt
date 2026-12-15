package de.khplay

import androidx.compose.ui.res.stringResource

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage

enum class Scene(val art:Int,val bg:Color,val accent:Color) {
    Dawn(R.drawable.dawn,Color(0xff382947),Color(0xffffc5ab)),
    Day(R.drawable.day,Color(0xff12363b),Color(0xffa4efcc)),
    Dusk(R.drawable.dusk,Color(0xff2a1c39),Color(0xffffb689)),
    Night(R.drawable.night,Color(0xff12152d),Color(0xffffda8d))
}
val cream = Color(0xfffff5e5)
val titleWeight = FontWeight(750)
val typeface = FontFamily(
    Font(R.font.nunito600, FontWeight.SemiBold),
    Font(R.font.nunito750, titleWeight),
    Font(R.font.nunito900, FontWeight.Black)
)
val accent @Composable get() = MaterialTheme.colorScheme.primary
val bg @Composable get() = MaterialTheme.colorScheme.background
val quiet @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val panel @Composable get() = MaterialTheme.colorScheme.surface

@Composable fun World(content:@Composable (Scene)->Unit) {
    val lake = rememberLake()
    val scene = lake.phase
    val ice = lake.cold && scene == Scene.Day
    val color by animateColorAsState(if(ice) Color(0xff183043) else scene.bg,tween(1200))
    val glow by animateColorAsState(if(ice) Color(0xffb5e3fc) else scene.accent,tween(1200))
    MaterialTheme(colorScheme=darkColorScheme(primary=glow,onPrimary=color,background=color,
        surface=lerp(color,glow,.115f),surfaceVariant=lerp(color,glow,.18f),
        secondaryContainer=lerp(color,glow,.2f),onSecondaryContainer=cream,onSurfaceVariant=lerp(color,cream,.72f),
        onSurface=cream,onBackground=cream)) {
        CompositionLocalProvider(LocalLake provides lake) {
            ProvideTextStyle(LocalTextStyle.current.copy(fontFamily=typeface,color=cream)) { content(scene) }
        }
    }
}

// Draw over the preceding edge without moving content when loading starts or ends.
@Composable
fun LoadingBar(modifier: Modifier = Modifier) {
    Box(Modifier.fillMaxWidth().zIndex(1f).height(0.dp).wrapContentHeight(Alignment.Bottom, unbounded = true)) {
        LinearProgressIndicator(modifier.fillMaxWidth())
    }
}

@Composable fun Label(value:String,size:Int=16, strong:Boolean=true,color:Color=cream,lines:Int=1,mod:Modifier=Modifier) {
    Text(value,mod,fontSize=size.sp,lineHeight=(size*1.22f).sp,fontFamily=typeface,
        fontWeight=when {
            !strong -> FontWeight.SemiBold
            size >= 20 -> FontWeight.Black
            else -> titleWeight
        },color=color,
        style=LocalTextStyle.current.copy(lineBreak=if (lines == Int.MAX_VALUE) LineBreak.Heading else LineBreak.Simple),
        maxLines=lines,overflow=TextOverflow.Ellipsis)
}
// Reserve the same space for every row, including the playing track's equalizer.
@Composable
fun numberColumnWidth(count: Int, size: Int): Dp {
    val digits = count.toString().length.coerceAtLeast(2)
    val measure = rememberTextMeasurer()
    val style = TextStyle(fontFamily = typeface, fontWeight = FontWeight.SemiBold, fontSize = size.sp)
    val width = measure.measure("0".repeat(digits), style).size.width
    return with(LocalDensity.current) { maxOf(21.dp, width.toDp()) + 12.dp }
}

@Composable fun Action(icon: ImageVector,description:String,mod:Modifier=Modifier,tint:Color=cream,size:Int=25,act:()->Unit) {
    IconButton(onClick=act,modifier=mod) { Icon(icon,description,Modifier.size(size.dp),tint) }
}
@Composable
fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) .97f else 1f,
        animationSpec = tween(if (pressed) 140 else 100, easing = LinearOutSlowInEasing),
        label = "Press"
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
fun Modifier.albumClick(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    return pressScale(source).clickable(
        interactionSource = source, indication = LocalIndication.current,
        onClickLabel = stringResource(R.string.open_album), onClick = onClick
    )
}

@Composable
fun PlayButton(active: Boolean, action: () -> Unit, diameter: Dp = 48.dp,
               description: String = if (active) "Pause" else stringResource(R.string.play)) {
    val source = remember { MutableInteractionSource() }
    IconButton(onClick = action, interactionSource = source,
        modifier = Modifier.size(diameter).pressScale(source).background(accent, CircleShape)) {
        Icon(if (active) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, description,
            Modifier.size(diameter * .58f), bg)
    }
}

@Composable fun Cover(album:Album,mod:Modifier, shape: RoundedCornerShape = RoundedCornerShape(14.dp)) {
    BoxWithConstraints(mod.clip(shape).background(panel).border(1.dp,cream.copy(alpha=.13f),shape), contentAlignment=Alignment.Center) {
        // Avoid downloading multi-megabyte originals for small icons.
        val large = constraints.maxWidth > 117
        val sources = remember(album.cover, large) { coverSources(album.cover, large) }
        var attempt by remember(sources) { mutableIntStateOf(0) }
        val source = sources.getOrNull(attempt)
        if (source == null) {
            Icon(Icons.Rounded.MusicNote, null, Modifier.fillMaxSize(.44f), tint=quiet)
        } else {
            AsyncImage(source, null, Modifier.matchParentSize(),
                contentScale=ContentScale.Crop, filterQuality=FilterQuality.Medium,
                onError={ attempt++ })
        }
    }
}
val Lake.sky get()=skyShade.compositeOver(when {
    overcast -> when(phase) {
        Scene.Night -> Color(0xff222943)
        Scene.Dusk -> Color(0xff43465f)
        else -> Color(0xff55677f)
    }
    cold && phase == Scene.Day -> Color(0xff47699c)
    else -> phase.upperSky
})
private val skyShade = Color(0x65171532)
private val Scene.upperSky get()=when(this) { Scene.Night -> Color(0xff131638); Scene.Dawn -> Color(0xff805997); Scene.Day -> Color(0xff4385c8); Scene.Dusk -> Color(0xff542d78) }

@Composable
fun Hero(first: Song?, count: Int, shuffled: Boolean, loading: Boolean, tooShort: Boolean,
         retry: () -> Unit, play: () -> Unit, tracks: () -> Unit, random: () -> Unit) {
    val lake = LocalLake.current
    Box {
        Landscape(lake)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to skyShade, .33f to Color.Transparent)))
        Row(Modifier.padding(horizontal=18.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
            Image(ImageBitmap.imageResource(R.drawable.pixel_star),null,Modifier.size(34.dp),filterQuality=FilterQuality.None)
            Spacer(Modifier.width(6.dp))
            Label("KHPlay",26)
            Spacer(Modifier.weight(1f))
            lake.weather?.let {
                Label("${it.celsius} °C · ${stringResource(it.sky.title)}",13,
                    mod=Modifier.weight(3f,fill=false).background(Color(0x88171532),CircleShape)
                        .padding(horizontal=10.dp,vertical=5.dp))
                Spacer(Modifier.width(6.dp))
            }
            if(first!=null) Action(Icons.Rounded.Casino,stringResource(R.string.random),Modifier.background(Color(0x55171532),CircleShape),act=random)
        }
    }
    Row(Modifier.padding(horizontal=16.dp,vertical=6.dp).fillMaxWidth()
        .clip(RoundedCornerShape(22.dp))
        .background(Brush.horizontalGradient(listOf(panel,lerp(bg,accent,.19f))))
        .padding(end=10.dp),verticalAlignment=Alignment.CenterVertically) {
        if (first != null) {
            Row(Modifier.weight(1f).clickable(onClickLabel=stringResource(R.string.tracks),onClick=tracks)
                .padding(11.dp),verticalAlignment=Alignment.CenterVertically) {
                Cover(first.album,Modifier.size(58.dp))
                Column(Modifier.weight(1f).padding(start=12.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Label(mixLabel(count),13,color=accent,mod=Modifier.weight(1f,fill=false))
                        if(shuffled) Icon(Icons.Rounded.Shuffle,null,Modifier.padding(start=5.dp).size(14.dp),accent)
                        Icon(Icons.Rounded.KeyboardArrowDown,null,Modifier.size(18.dp),accent)
                    }
                    Label(first.name,17,lines=2)
                    Label(first.album.name,13,false,quiet)
                }
            }
            PlayButton(false,play,50.dp,stringResource(R.string.mix_play,first.name))
        } else {
            val text = when {
                loading -> R.string.mix_loading
                tooShort -> R.string.all_short
                else -> R.string.retry_list
            }
            Label(stringResource(text),15,lines=4,mod=Modifier.weight(1f).padding(18.dp))
            if (loading) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp),strokeWidth=3.dp)
            else if (!tooShort) Action(Icons.Rounded.Refresh,stringResource(R.string.retry_list),act=retry)
        }
    }
}

@Composable
private fun mixLabel(count: Int) = stringResource(R.string.mix)+" · "+trackCount(count)

@Composable
fun trackCount(count: Int) = if (count==1) stringResource(R.string.one_track) else stringResource(R.string.track_count,count)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MixTracks(songs: List<Song>, first: Int, shuffled: Boolean, dismiss: () -> Unit, play: (Int) -> Unit) {
    ModalBottomSheet(onDismissRequest=dismiss,containerColor=bg) {
        Heading(mixLabel(songs.size))
        if (shuffled && songs.size>1) {
            Label(stringResource(R.string.mix_shuffle),14,false,quiet,2,Modifier.padding(horizontal=20.dp))
        }
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
            items(listOf(first)+songs.indices.filter { it!=first },key={songs[it].url}) { index ->
                val song = songs[index]
                Row(Modifier.fillMaxWidth().clickable { play(index) }.padding(horizontal=20.dp,vertical=8.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Cover(song.album,Modifier.size(48.dp))
                    Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
                        Label(song.name,16,color=if(index==first) accent else cream,lines=Int.MAX_VALUE)
                        Label(song.album.name,14,false,quiet,2)
                    }
                    Label(song.time,13,false,quiet)
                }
            }
        }
    }
}

@Composable
fun PlayerArtwork(album: Album, active: Boolean, width: Dp) {
    val shape = RoundedCornerShape(21.dp)
    Box(Modifier.width(width), contentAlignment=Alignment.TopCenter) {
        Cover(album, Modifier.padding(top=36.dp).fillMaxWidth().aspectRatio(1f)
            .shadow(16.dp, shape), shape)
        val winter = LocalLake.current.cold
        val listener = when {
            winter && active -> R.drawable.listening_winter
            winter -> R.drawable.napping_winter
            active -> R.drawable.listening
            else -> R.drawable.napping
        }
        Image(ImageBitmap.imageResource(listener),null,
            Modifier.offset(y=if(winter) (-14).dp else 0.dp).size(96.dp,if(winter) 60.dp else 46.dp),
            filterQuality=FilterQuality.None)
    }
}

@Composable
fun Modifier.playerLight(): Modifier {
    val light = accent.copy(alpha=.19f)
    return background(bg).drawWithCache {
        val halo = Brush.radialGradient(listOf(light,Color.Transparent),
            center=Offset(size.width / 2, size.height * .32f),radius=size.minDimension * .85f)
        onDrawBehind { drawRect(halo) }
    }
}
