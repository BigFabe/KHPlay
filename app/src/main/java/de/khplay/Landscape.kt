package de.khplay

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Size
import kotlin.math.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class Sprite(val offset: IntOffset, val size: IntSize, val group: String)
private data class AnimationSheet(
    val atlas: ImageBitmap,
    val sprites: List<Sprite>,
    val frames: List<IntArray>
)

// tools/art.py stores each distinct sprite once. A frame is a sequence of
// (sprite index, x, y) triples in back-to-front drawing order.
private fun AssetManager.loadSheet(name: String): AnimationSheet {
    val atlas = open("lake/$name.png").use { BitmapFactory.decodeStream(it).asImageBitmap() }
    val data = open("lake/$name.json").bufferedReader().use { JSONObject(it.readText()) }
    val sprites = data.getJSONArray("sprites")
    val frames = data.getJSONArray("frames")
    return AnimationSheet(
        atlas,
        List(sprites.length()) { i ->
            val rect = sprites.getJSONArray(i)
            Sprite(IntOffset(rect.getInt(0), rect.getInt(1)), IntSize(rect.getInt(2), rect.getInt(3)), rect.getString(4))
        },
        List(frames.length()) { i ->
            val frame = frames.getJSONArray(i)
            IntArray(frame.length()) { frame.getInt(it) }
        }
    )
}

internal suspend fun animateLandscape(advance: () -> Unit) {
    val motion = currentCoroutineContext()[MotionDurationScale]
    while (true) {
        // The first scaleFactor read can initialize Compose state. It must run
        // outside snapshotFlow's read-only snapshot, even when animations are off.
        val scale = motion?.scaleFactor ?: 1f
        if (scale > 0f) {
            delay((125 * scale).toLong().coerceIn(64L, 1250L))
            advance()
        } else {
            delay(1000)
        }
    }
}

@Composable
fun Landscape(lake: Lake) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            animateLandscape { tick++ }
        }
    }

    Crossfade(lake, animationSpec = tween(900)) { view ->
        val phase = view.phase
        val background = ImageBitmap.imageResource(view.terrain())
        val layers = atmosphere(phase)
        val resources = LocalResources.current
        val sheet by produceState<AnimationSheet?>(null, phase) {
            value = withContext(Dispatchers.IO) {
                // A missing or unreadable animation should leave the still landscape visible.
                try {
                    resources.assets.loadSheet(phase.name.lowercase())
                } catch (e: Exception) {
                    android.util.Log.w("KHPlay", "Landscape animation unavailable", e)
                    null
                }
            }
        }
        // One transform for the background and every cel keeps the pixels aligned.
        Canvas(Modifier.fillMaxWidth().clipToBounds().aspectRatio(background.width.toFloat() / background.height)) {
            scale(size.width / background.width, size.height / background.height, Offset.Zero) {
                val t = tick
                drawSky(view,layers,t)
                layer(background)
                drawAir(view,layers,background,t)
                val animation = sheet
                if (animation == null) {
                    drawWeather(view,layers,t)
                    return@scale
                }
                val frame = animation.frames[tick % animation.frames.size]
                for (i in frame.indices step 3) {
                    val sprite = animation.sprites[frame[i]]
                    if (!view.visible(sprite.group)) continue
                    drawImage(
                        animation.atlas, srcOffset = sprite.offset, srcSize = sprite.size,
                        dstOffset = IntOffset(frame[i + 1], frame[i + 2]), dstSize = sprite.size,
                        filterQuality = FilterQuality.None
                    )
                }
                drawWeather(view,layers,t)
            }
        }
    }
}

private fun Lake.visible(group: String) = when(group) {
    "always" -> true
    "inside" -> !outside
    "jetty" -> outside
    "coat" -> outside && cold
    "stars" -> !overcast
    "boat" -> fair && season != Season.Summer
    "fishing" -> fair && season == Season.Summer
    "fair" -> fair
    else -> false
}

private fun Lake.terrain() = when {
    snow -> listOf(R.drawable.dawn_snow,R.drawable.day_snow,R.drawable.dusk_snow,R.drawable.night_snow)
    cold -> listOf(R.drawable.dawn_winter,R.drawable.day_winter,R.drawable.dusk_winter,R.drawable.night_winter)
    season == Season.Spring -> listOf(R.drawable.dawn_spring,R.drawable.day_spring,R.drawable.dusk_spring,R.drawable.night_spring)
    season == Season.Autumn -> listOf(R.drawable.dawn_autumn,R.drawable.day_autumn,R.drawable.dusk_autumn,R.drawable.night_autumn)
    else -> null
}?.get(phase.ordinal) ?: phase.art

private data class Layers(
    val sky: ImageBitmap, val peaks: ImageBitmap, val clouds: ImageBitmap,
    val light: ImageBitmap, val ceiling: ImageBitmap, val mist: ImageBitmap, val umbrella: ImageBitmap,
    val aurora: ImageBitmap?
)

@Composable
private fun atmosphere(phase: Scene): Layers {
    val i = phase.ordinal
    return Layers(
        ImageBitmap.imageResource(listOf(R.drawable.dawn_sky,R.drawable.day_sky,R.drawable.dusk_sky,R.drawable.night_sky)[i]),
        ImageBitmap.imageResource(listOf(R.drawable.dawn_peaks,R.drawable.day_peaks,R.drawable.dusk_peaks,R.drawable.night_peaks)[i]),
        ImageBitmap.imageResource(listOf(R.drawable.dawn_clouds,R.drawable.day_clouds,R.drawable.dusk_clouds,R.drawable.night_clouds)[i]),
        ImageBitmap.imageResource(if(phase == Scene.Night) R.drawable.moon else R.drawable.sun),
        ImageBitmap.imageResource(R.drawable.stratus), ImageBitmap.imageResource(R.drawable.mist),
        ImageBitmap.imageResource(R.drawable.umbrella),
        if (phase==Scene.Night) ImageBitmap.imageResource(R.drawable.aurora) else null
    )
}

private fun DrawScope.layer(bitmap: ImageBitmap, x: Int = 0, y: Int = 0, opacity: Float = 1f, width: Int = bitmap.width) {
    drawImage(bitmap, dstOffset=IntOffset(x,y), dstSize=IntSize(width,bitmap.height*width/bitmap.width),
        alpha=opacity,filterQuality=FilterQuality.None)
}

private fun DrawScope.bank(bitmap: ImageBitmap, offset: Int, y: Int, opacity: Float) {
    val x = offset.mod(bitmap.width)
    layer(bitmap,x,y,opacity)
    layer(bitmap,x-bitmap.width,y,opacity)
}

private fun DrawScope.pixel(x: Int,y: Int,color: Color,w: Int=1,h: Int=1) {
    drawRect(color,Offset(x.toFloat(),y.toFloat()),Size(w.toFloat(),h.toFloat()))
}

// Two independently drifting curtains. Offset narrow columns vertically so the
// folds unfurl while individual rays stay aligned to the lake's pixel grid.
private fun DrawScope.northernLights(ribbons: ImageBitmap, t: Int, cover: Int) {
    val angle = (t % 384) * (2 * PI / 384)
    for (band in 0..1) {
        val drift = if (band == 0) t/2 else -t/3
        val opacity = (.82 + .16*sin(angle*2+band*PI)) * (1-cover/100.0)
        for (x in 0 until 288 step 3) {
            val src = (x + drift).mod(288)
            val fold = sin(angle*2+x*.031+band) + .55*sin(angle*3-x*.057)
            drawImage(ribbons,srcOffset=IntOffset(src,64*band),srcSize=IntSize(3,64),
                dstOffset=IntOffset(x,(4*fold).roundToInt()),dstSize=IntSize(3,64),
                alpha=opacity.toFloat(),blendMode=BlendMode.Screen,filterQuality=FilterQuality.None)
        }
    }
}

private fun DrawScope.drawSky(view: Lake, art: Layers,t: Int) {
    val w = view.weather
    val speed = 1 + (w?.wind ?: 0).coerceAtMost(60)/12
    val night = view.phase == Scene.Night
    val cover = w?.clouds ?: if(view.cold) 12 else 30
    layer(art.sky)
    if (view.phase == Scene.Day && view.cold && !view.overcast) {
        drawRect(Brush.verticalGradient(listOf(Color(0xff47699c),Color(0xffb7d9e8),Color(0xffffe6ce)),endY=88f),size=Size(288f,118f))
    }
    if (!view.overcast) {
        art.aurora?.let { northernLights(it,t,cover) }
        val diameter = when { night -> 70; view.cold -> 42; view.hot -> 86; else -> 66 }
        val x = if (night) 202 else view.sunX
        val y = if (night) 51 else view.sunY
        layer(art.light,x-diameter/2,y-diameter/2,width=diameter)
        if (cover > 10) bank(art.clouds,t*speed/6,0,(cover/35f).coerceAtMost(1f))
        if (cover > 45) bank(art.ceiling,t*speed/3,-37,(cover-45)/65f)
    } else {
        pixel(0,0,if (night) Color(0xff343c62) else Color(0xffbbc8d3),288,118)
        bank(art.ceiling,t*speed/5,8,.95f)
        bank(art.ceiling,107+t*speed/3,-12,.75f)
        bank(art.ceiling,43+t*speed/2,-34,.6f)
        if (night || view.phase == Scene.Dusk) pixel(0,0,view.phase.bg.copy(alpha=if(night) .75f else .43f),288,118)
        if (w?.sky == Sky.Storm) {
            pixel(0,0,Color(0x64312753),288,118)
            // A distant fork behind the ridge, without flashing the screen.
            val beat = t % 117
            if (beat in 1..5) {
                val start = 164 + (t/117*47)%76
                for (i in 0..min(beat*18,53)) {
                    val dx = i/2 - (i/14)*6 + (i*13%5)/2
                    pixel(start-dx,36+i,Color(0xffffeecf).copy(alpha=(6-beat)/6f),2)
                    if(i in 18..31) pixel(start-3+(i-18)/2,36+i,Color(0x99ffeecf))
                }
            }
        }
    }
    layer(art.peaks)
    if (view.overcast) pixel(0,0,Color(0x33233254),288,118)
    if (w?.sky == Sky.Fog) {
        pixel(0,0,Color(0x85a4b7c8),288,118)
        for (i in 0..3) bank(art.mist,t/(i+2)+71*i,55+i*14,.9f)
    }
}

private fun DrawScope.drawAir(view: Lake, art: Layers, land: ImageBitmap,t: Int) {
    if (view.overcast) pixel(0,0,Color(0x351b2840),288,176)
    if (view.weather?.sky == Sky.Fog) {
        bank(art.mist,125+t/2,104,.82f)
        bank(art.mist,62+t/3,119,.55f)
    }
    if (view.phase == Scene.Night && !view.overcast) {
        for (i in 0..15) {
            val wave = sin(t*.06+i*1.7)
            val color = if(i%3==0) Color(0xffcb9afe) else Color(0xff75ffda)
            val x = 170+i*17%57+(wave*3).roundToInt()
            pixel(x,123+i*7%30,color.copy(alpha=(.18+.1*wave).toFloat()),5+i%6)
        }
    }
    if (view.cold || view.overcast) {
        val warmth = (.1f + .02f*sin(t*.23f))
        for (x in listOf(87,102)) {
            pixel(x-4,109,Color(0xffffb951).copy(alpha=.36f),9,10)
            for (r in 1..3) pixel(x-4-r*2,109-r*2,Color(0xffffa337).copy(alpha=warmth/r),9+4*r,10+4*r)
        }
    }
    if (view.hot) {
        // Refract narrow strips of the distant shore and its reflection.
        for (i in 0..14) {
            val y = 110+i*2
            val dx = (sin(t*.42+i*1.6)*2).roundToInt()
            drawImage(land,srcOffset=IntOffset(121,y),srcSize=IntSize(132,1),
                dstOffset=IntOffset(121+dx,y),dstSize=IntSize(132,1),filterQuality=FilterQuality.None)
        }
        pixel(0,0,Color(0x24ffad43),288,176)
        bank(art.mist,t/3,94,.32f)
    }
}

private fun DrawScope.drawWeather(view: Lake, art: Layers,t: Int) {
    val w = view.weather
    val wind = (w?.wind ?: 6).coerceAtMost(60)
    val storm = w?.sky == Sky.Storm
    if (w?.sky == Sky.Rain || storm) {
        if (view.outside) layer(art.umbrella,121,if(view.cold) 97 else 102)
        val slant = 1+wind/14
        repeat(if(storm) 148 else 86) { i ->
            val y = (i*137+t*(6+i%5)) % 180
            val x = (i*91+t*slant+i*i) % 288
            if (view.outside && x in 122..158 && y in 115..138) return@repeat
            for (j in 0..2+i%4) pixel(x+j*slant/6,y+j,Color(0x91c8e7ff))
        }
        repeat(13) { i ->
            val r = (t+i*3)%8
            val x = 172+(i*37+(t+i*3)/8*19)%60
            val y = 122+(i*17)%30
            val c = Color(0xffdef5ff).copy(alpha=(8-r)/11f)
            if(r==0) pixel(x,y-2,c,1,3)
            else {
                pixel(x-r,y,c,2)
                pixel(x+r,y,c,2)
                pixel(x-r/2,y+1,c,r)
            }
        }
    }
    if (view.snow) repeat(92) { i ->
        val y = (i*73+t*(2+i%4)/3)%178
        val x = (i*113+t*wind/22+round(5*sin(i+t*.13)).toInt()).mod(288)
        pixel(x,y,if(i%3==0) Color.White else Color(0xbde4f2ff),if(i%5==0) 2 else 1)
        if(i%11==0) pixel(x,y-1,Color.White,1,3)
    }
    if (w?.sky == Sky.Fog) bank(art.mist,t/2,133,.4f)
    if (view.hot || (view.cold && !view.overcast)) {
        repeat(7) { i ->
            val a = (t+i*7)%29
            val x = 172+(i*29+17*((t+i*7)/29))%68
            val y = 124+i*9%29
            if(a<6) {
                val r = min(a,5-a)
                val c = if(view.hot) Color(0xffffeb98) else Color(0xffe6fbff)
                pixel(x-r,y,c,2*r+1)
                pixel(x,y-r,c,1,2*r+1)
            }
        }
    }
    if (!view.cold && view.season in listOf(Season.Spring,Season.Autumn)) {
        val spring = view.season == Season.Spring
        repeat(12) { i ->
            val a = (t+i*31)%144
            val x = ((if(i%2==0) 26 else 246) + (a*(wind+9))/24 + (7*sin(i+a*.12)).roundToInt())%288
            val y = 68+a*2/3+(4*sin(a*.17+i)).roundToInt()
            pixel(x,y,if(spring) Color(0xffffccdc) else Color(0xffffa03e),1+a/4%3)
            pixel(x+1,y+1,if(spring) Color(0xffee8ba9) else Color(0xffc25724))
        }
    }
    if (wind >= 25 || w?.sky == Sky.Wind) repeat(5) { i ->
        val x = (t*(3+wind/15)+i*83)%344-56
        for(j in 0..30) pixel(x+j,60+i*20+round(2*sin((j+t)*.12)).toInt(),Color(0x72edf5ff))
    }
}
