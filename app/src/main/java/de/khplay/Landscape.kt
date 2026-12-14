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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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

private data class Sprite(val offset: IntOffset, val size: IntSize)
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
            Sprite(IntOffset(rect.getInt(0), rect.getInt(1)), IntSize(rect.getInt(2), rect.getInt(3)))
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
fun Landscape(scene: Scene) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            animateLandscape { tick++ }
        }
    }

    Crossfade(scene, animationSpec = tween(1200)) { phase ->
        val background = ImageBitmap.imageResource(phase.art)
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
        Canvas(Modifier.fillMaxWidth().aspectRatio(background.width.toFloat() / background.height)) {
            scale(size.width / background.width, size.height / background.height, Offset.Zero) {
                drawImage(background, dstSize = IntSize(background.width, background.height),
                    filterQuality = FilterQuality.None)
                val animation = sheet ?: return@scale
                val frame = animation.frames[tick % animation.frames.size]
                for (i in frame.indices step 3) {
                    val sprite = animation.sprites[frame[i]]
                    drawImage(
                        animation.atlas, srcOffset = sprite.offset, srcSize = sprite.size,
                        dstOffset = IntOffset(frame[i + 1], frame[i + 2]), dstSize = sprite.size,
                        filterQuality = FilterQuality.None
                    )
                }
            }
        }
    }
}
