package de.khplay

import androidx.compose.ui.res.stringResource

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import java.time.LocalTime
import kotlinx.coroutines.delay

enum class Scene(val art:Int,val bg:Color,val accent:Color,val title:Int) {
    Dawn(R.drawable.dawn,Color(0xff382947),Color(0xffffc5ab),R.string.dawn),
    Day(R.drawable.day,Color(0xff12363b),Color(0xffa4efcc),R.string.day),
    Dusk(R.drawable.dusk,Color(0xff2a1c39),Color(0xffffb689),R.string.dusk),
    Night(R.drawable.night,Color(0xff12152d),Color(0xffffda8d),R.string.night)
}
fun now() = when(LocalTime.now().hour) {
    in 5..9 -> Scene.Dawn
    in 10..16 -> Scene.Day
    in 17..20 -> Scene.Dusk
    else -> Scene.Night
}
val cream = Color(0xfffff5e5)
val typeface = FontFamily(Font(R.font.nunito600),Font(R.font.nunito900,FontWeight.Black))
val accent @Composable get() = MaterialTheme.colorScheme.primary
val bg @Composable get() = MaterialTheme.colorScheme.background
val quiet @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val panel @Composable get() = MaterialTheme.colorScheme.surface

@Composable fun World(content:@Composable (Scene)->Unit) {
    var scene by remember { mutableStateOf(now()) }
    LaunchedEffect(Unit) { while(true) { scene=now(); delay(15000) } }
    val color by animateColorAsState(scene.bg,tween(1200))
    val glow by animateColorAsState(scene.accent,tween(1200))
    MaterialTheme(colorScheme=darkColorScheme(primary=glow,onPrimary=color,background=color,
        surface=lerp(color,glow,.115f),surfaceVariant=lerp(color,glow,.18f),
        secondaryContainer=lerp(color,glow,.2f),onSecondaryContainer=cream,onSurfaceVariant=lerp(color,cream,.72f),
        onSurface=cream,onBackground=cream)) {
        ProvideTextStyle(LocalTextStyle.current.copy(fontFamily=typeface,color=cream)) { content(scene) }
    }
}

@Composable fun Label(value:String,size:Int=16, strong:Boolean=true,color:Color=cream,lines:Int=1,mod:Modifier=Modifier) {
    Text(value,mod,fontSize=size.sp,lineHeight=(size*1.22f).sp,fontFamily=typeface,
        fontWeight=if(strong) FontWeight.Black else FontWeight.Normal,color=color,
        maxLines=lines,overflow=TextOverflow.Ellipsis)
}
@Composable fun Action(icon: ImageVector,description:String,mod:Modifier=Modifier,tint:Color=cream,size:Int=25,act:()->Unit) {
    IconButton(onClick=act,modifier=mod) { Icon(icon,description,Modifier.size(size.dp),tint) }
}
@Composable fun Cover(album:Album,mod:Modifier) {
    val shape = RoundedCornerShape(14.dp)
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
val Scene.sky get()=skyShade.compositeOver(upperSky)
private val skyShade = Color(0x65171532)
private val Scene.upperSky get()=when(this) { Scene.Night -> Color(0xff131638); Scene.Dawn -> Color(0xff805997); Scene.Day -> Color(0xff4385c8); Scene.Dusk -> Color(0xff542d78) }

@Composable fun Hero(scene:Scene,ready:Boolean,loading:Boolean,retry:()->Unit,play:()->Unit,random:()->Unit) {
    Box {
        Landscape(scene)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to skyShade, .33f to Color.Transparent)))
        Row(Modifier.padding(horizontal=18.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
            Image(ImageBitmap.imageResource(R.drawable.pixel_star),null,Modifier.size(34.dp),filterQuality=FilterQuality.None)
            Spacer(Modifier.width(6.dp))
            Label("KHPlay",26)
            Spacer(Modifier.weight(1f))
            if(ready) Action(Icons.Rounded.Casino,stringResource(R.string.random),Modifier.background(Color(0x55171532),CircleShape),act=random)
        }
    }
    Row(Modifier.padding(horizontal=16.dp,vertical=6.dp).fillMaxWidth()
        .background(Brush.horizontalGradient(listOf(panel,lerp(bg,accent,.19f))),RoundedCornerShape(26.dp))
        .padding(start=18.dp,end=12.dp,top=10.dp,bottom=10.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(stringResource(R.string.mix),14,color=accent)
            Label(stringResource(scene.title),28)
        }
        val button=Modifier.size(54.dp).shadow(6.dp,CircleShape,spotColor=accent).background(accent,CircleShape)
        when {
            ready -> Action(Icons.Rounded.PlayArrow,stringResource(R.string.mix_play),button,bg,34,play)
            loading -> Box(button,contentAlignment=Alignment.Center) {
                CircularProgressIndicator(Modifier.size(25.dp),color=bg,strokeWidth=3.dp)
            }
            else -> Action(Icons.Rounded.Refresh,stringResource(R.string.retry_list),button,bg,28,retry)
        }
    }
}

@Composable
fun PlayerArtwork(album: Album, active: Boolean) {
    val shape = RoundedCornerShape(21.dp)
    Box(Modifier.widthIn(max=360.dp).fillMaxWidth(), contentAlignment=Alignment.TopCenter) {
        Cover(album, Modifier.padding(top=36.dp).fillMaxWidth().aspectRatio(1f)
            .shadow(16.dp,shape).background(panel,shape)
            .border(1.dp,accent.copy(alpha=.32f),shape).padding(7.dp))
        Image(ImageBitmap.imageResource(if(active) R.drawable.listening else R.drawable.napping),
            null, Modifier.size(96.dp,46.dp), filterQuality=FilterQuality.None)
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
