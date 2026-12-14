package de.khplay

import android.content.ComponentName
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

// Only bind on playback, or to reconnect to music already playing in this process.
class PlayerConnection(private val context: Context) {
    var player by mutableStateOf<MediaController?>(null)
        private set
    private var future: ListenableFuture<MediaController>? = null
    private var pending: ((MediaController) -> Unit)? = null

    fun connect(action: ((MediaController) -> Unit)? = null) {
        player?.let {
            action?.invoke(it)
            return
        }
        pending = action
        if (future != null) return
        val attempt = try {
            val token = SessionToken(context, ComponentName(context, Playback::class.java))
            MediaController.Builder(context, token).setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    if (controller === player) release()
                }
            }).buildAsync()
        } catch (e: Exception) {
            failed(e)
            return
        }
        future = attempt
        attempt.addListener({
            if (future !== attempt) return@addListener
            val connected = try {
                attempt.get()
            } catch (e: Exception) {
                failed(e)
                return@addListener
            }
            player = connected
            val play = pending
            pending = null
            play?.invoke(connected)
        }, ContextCompat.getMainExecutor(context))
    }

    private fun failed(e: Exception) {
        Log.w("KHPlay", "Player connection failed", e)
        release()
        Toast.makeText(context, R.string.error_play, Toast.LENGTH_LONG).show()
    }

    fun release() {
        val old = future
        future = null
        pending = null
        player = null
        if (old != null) MediaController.releaseFuture(old)
    }
}
