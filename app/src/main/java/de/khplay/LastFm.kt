package de.khplay

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

const val SCROBBLING = "last_enabled"
const val LAST_USER = "last_user"
const val LAST_ERROR = "last_error"
const val LAST_SENT = "last_sent"
const val LAST_PENDING = "last_pending"
private const val AUTH = "last_auth"

fun signLastFm(params: Map<String,String>, secret: String): String {
    val data = params.toSortedMap().entries.joinToString("") { it.key + it.value } + secret
    return MessageDigest.getInstance("MD5").digest(data.toByteArray()).joinToString("") {
        (it.toInt() and 255).toString(16).padStart(2,'0')
    }
}

fun scrobbleDue(duration:Long, played:Long) =
    duration > 30_000 && played >= minOf((duration+1)/2,240_000)

private fun vaultKey(): SecretKey {
    val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    val alias="khplay.lastfm"
    return store.getKey(alias,null) as? SecretKey ?: KeyGenerator.getInstance("AES","AndroidKeyStore").run {
        init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        generateKey()
    }
}

private fun encrypt(data:JSONObject):String {
    val cipher=Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE,vaultKey())
    return Base64.encodeToString(cipher.iv+cipher.doFinal(data.toString().toByteArray()),Base64.NO_WRAP)
}

private fun decrypt(source:String):JSONObject {
    val data=Base64.decode(source,Base64.NO_WRAP)
    val cipher=Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE,vaultKey(),GCMParameterSpec(128,data,0,12))
    return JSONObject(String(cipher.doFinal(data,12,data.size-12),Charsets.UTF_8))
}

private fun form(s:String)=URLEncoder.encode(s,"UTF-8")

private fun request(account:JSONObject,method:String,params:Map<String,String> = emptyMap()):JSONObject {
    val fields=params+mapOf("api_key" to account.getString("key"),"method" to method)
    val signature=signLastFm(fields,account.getString("secret"))
    val body=(fields+mapOf("api_sig" to signature,"format" to "json")).entries.joinToString("&") {
        form(it.key)+"="+form(it.value)
    }
    val endpoint="https://ws.audioscrobbler.com/2.0/"
    val auth=method.startsWith("auth.")
    val conn=URL(if(auth) "$endpoint?$body" else endpoint).openConnection() as HttpURLConnection
    try {
        conn.instanceFollowRedirects=false
        conn.connectTimeout=10000
        conn.readTimeout=12000
        conn.setRequestProperty("User-Agent","KHPlay/0.1 (Android)")
        if(!auth) {
            conn.doOutput=true
            conn.requestMethod="POST"
            conn.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8")
            conn.outputStream.use { it.write(body.toByteArray()) }
        }
        check(conn.responseCode in 200..299)
        val result=JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        check(!result.has("error"))
        return result
    } finally { conn.disconnect() }
}

class LastFm(private val prefs:SharedPreferences) {
    fun begin(key:String, secret:String):String {
        val account=JSONObject().put("key",key).put("secret",secret)
        val token=request(account,"auth.getToken").getString("token")
        prefs.edit().putString(AUTH,encrypt(account.put("token",token))).putBoolean(LAST_PENDING,true).apply()
        return "https://www.last.fm/api/auth/?api_key=${form(key)}&token=${form(token)}"
    }

    fun finish() {
        val account=decrypt(prefs.getString(AUTH,null)!!)
        val session=request(account,"auth.getSession",mapOf("token" to account.getString("token"))).getJSONObject("session")
        account.remove("token")
        account.put("session",session.getString("key"))
        prefs.edit().putString(AUTH,encrypt(account)).putString(LAST_USER,session.getString("name"))
            .remove(LAST_PENDING).putBoolean(SCROBBLING,true).apply()
    }

    fun disconnect() {
        prefs.edit().remove(AUTH).remove(LAST_USER).remove(SCROBBLING).remove(LAST_PENDING)
            .remove(LAST_ERROR).remove(LAST_SENT).apply()
    }

    fun send(song:Song,artist:String,started:Long,nowPlaying:Boolean) {
        val credentials=prefs.getString(AUTH,null) ?: return
        if(!prefs.getBoolean(SCROBBLING,false)) return
        val success=runCatching {
            val account=decrypt(credentials)
            val fields=mapOf("artist" to artist,"album" to song.album.name,"track" to song.name,
                "sk" to account.getString("session"))
            if(nowPlaying) request(account,"track.updateNowPlaying",fields)
            else {
                val response=request(account,"track.scrobble",fields+("timestamp" to started.toString()))
                check(response.getJSONObject("scrobbles").getJSONObject("@attr").getInt("accepted")==1)
            }
        }.isSuccess
        if(prefs.getString(AUTH,null)!=credentials) return
        if(!nowPlaying || !success) {
            val edit=prefs.edit().putBoolean(LAST_ERROR,!success)
            if(success) edit.putString(LAST_SENT,song.name)
            edit.apply()
        }
    }
}

// Count time spent playing, not the seek position or time spent buffering.
class LastFmListener(context:Context,private val player:Player,private val scope:CoroutineScope):Player.Listener {
    private val prefs=context.getSharedPreferences(OPTIONS,0)
    private val api=LastFm(prefs)
    private var start=0L
    private var elapsed=0L
    private var since:Long?=null
    private var sent=false
    private var previous:String?=null
    init {
        player.addListener(this)
        scope.launch {
            while(isActive) {
                update()
                delay(1000)
            }
        }
    }

    override fun onIsPlayingChanged(isPlaying:Boolean) = update()

    override fun onMediaItemTransition(mediaItem:MediaItem?,reason:Int) {
        if(previous!=mediaItem?.mediaId || reason!=Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) reset()
        previous=mediaItem?.mediaId
    }

    private fun reset() {
        start=0
        elapsed=0
        sent=false
        since=null
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun embeddedArtist(): String? {
        val tags=player.currentTracks.groups.firstOrNull { it.isSelected && it.type==C.TRACK_TYPE_AUDIO }
            ?.getTrackFormat(0)?.metadata ?: return null
        val credits=MediaMetadata.Builder().populateFromMetadata(tags).build()
        return (credits.artist ?: credits.albumArtist)?.toString()?.takeIf { it.isNotBlank() }
    }

    private fun update() {
        if(!prefs.getBoolean(SCROBBLING,false)) { reset(); return }
        val now=SystemClock.elapsedRealtime()
        since?.let { elapsed+=now-it }
        since=if(player.isPlaying) now else null
        if(!player.isPlaying || sent) return
        val item=player.currentMediaItem ?: return
        val announce=start==0L
        if(!announce && !scrobbleDue(player.duration,elapsed)) return
        if(announce) start=System.currentTimeMillis()/1000 else sent=true
        val song=Song.decode(item.mediaId)
        val artist=embeddedArtist()
            ?: song.album.artist.takeUnless { it in setOf("KHInsider","New Leaf","Piano Collection","Remix") }
            ?: song.album.name
        val timestamp=start
        scope.launch(Dispatchers.IO) { api.send(song,artist,timestamp,announce) }
    }
}
