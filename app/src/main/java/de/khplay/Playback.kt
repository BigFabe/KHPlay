package de.khplay

import android.util.Log
import android.content.SharedPreferences
import kotlinx.coroutines.*
import androidx.media3.common.*
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.*
import androidx.media3.datasource.cache.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class Playback : MediaSessionService() {
    companion object {
        var running = false
            private set
    }

    private lateinit var queue: Queue
    private lateinit var cache: SimpleCache
    private lateinit var session: MediaSession
    private lateinit var database: StandaloneDatabaseProvider

    private val options by lazy { getSharedPreferences(OPTIONS,0) }
    private val limit by lazy { CacheLimit(options.getInt(CACHE_MB,DEFAULT_CACHE_MB)) }
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        if (key==MIN_SECONDS || key==MP3) queue.update(key==MP3)
        if (key==CACHE_MB) work.launch(Dispatchers.IO) { limit.resize(cache,prefs.getInt(CACHE_MB,DEFAULT_CACHE_MB)) }
    }
    override fun onCreate() {
        super.onCreate()
        database = StandaloneDatabaseProvider(this)
        cache = SimpleCache(cacheDir.resolve("audio"), limit, database)
        options.registerOnSharedPreferenceChangeListener(changes)
        val cached = CacheDataSource.Factory().setCache(cache)
            .setUpstreamDataSourceFactory(DefaultHttpDataSource.Factory())
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        // Resolve only when Media3 opens a track. The HTML page ends in .mp3 even for FLAC.
        val source = ResolvingDataSource.Factory(cached) { spec ->
            val uri = Streams.get(spec.uri.toString(),spec.key ?: "flac")
            spec.buildUpon().setUri(uri).setKey(uri.path).build()
        }
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(source))
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.shuffleModeEnabled = options.getBoolean(SHUFFLE,false)
        LastFmListener(this,player,work)
        player.addListener(HistoryListener(options))
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                player.currentMediaItem?.localConfiguration?.uri?.let { Streams.invalidate(it.toString()) }
                Log.w("KHPlay", "Stream failed", error)
            }
        })
        queue=Queue(player,options)
        session = MediaSession.Builder(this, player).setCallback(queue).build()
        running = true
    }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session
    override fun onDestroy() {
        running = false
        options.unregisterOnSharedPreferenceChangeListener(changes)
        work.cancel()
        session.player.release()
        session.release()
        cache.release()
        database.close()
        super.onDestroy()
    }
}
