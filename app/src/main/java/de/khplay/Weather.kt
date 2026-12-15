package de.khplay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.ZonedDateTime
import java.util.zip.GZIPInputStream
import kotlin.math.*

private const val WEATHER = "lake_weather"
private const val REPORT = "report"
private const val MAX_BYTES = 2 * 1024 * 1024
private const val ACTION = "nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER"

enum class Season { Winter, Spring, Summer, Autumn }
enum class Sky(val title: Int) {
    Clear(R.string.clear_sky), Clouds(R.string.cloudy), Fog(R.string.fog),
    Rain(R.string.rain), Snow(R.string.snow), Storm(R.string.storm), Wind(R.string.windy)
}

data class Weather(
    val time: Long, val celsius: Int, val code: Int, val clouds: Int, val wind: Int,
    val rise: Long, val set: Long, val south: Boolean
) {
    val sky get() = when (code) {
        in 200..299 -> Sky.Storm
        in 300..599 -> Sky.Rain
        in 600..699 -> Sky.Snow
        771, 781 -> Sky.Wind
        in 700..799 -> Sky.Fog
        else -> if (clouds > 25) Sky.Clouds else Sky.Clear
    }

    fun fresh(now: Long) = now - time in -300L..10800L

    // Keep only the fields needed to draw the lake, never the place or coordinates.
    fun encode() = JSONArray(listOf(time,celsius,code,clouds,wind,rise,set,south)).toString()

    companion object {
        fun decode(value: String) = with(JSONArray(value)) {
            Weather(getLong(0),getInt(1),getInt(2),getInt(3),getInt(4),getLong(5),getLong(6),getBoolean(7))
        }
    }
}

private fun unpack(bytes: ByteArray): String = GZIPInputStream(bytes.inputStream()).use { input ->
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        require(output.size() + n <= MAX_BYTES)
        output.write(buffer,0,n)
    }
    output.toString("UTF-8")
}

// Breezy sends all locations in WeatherGz and the primary location in legacy WeatherJson.
internal fun readWeather(gzip: ByteArray?, legacy: String?, now: Long): Weather? {
    return try {
        val data = if (gzip != null) {
            val places = JSONArray(unpack(gzip))
            (0 until places.length()).asSequence().mapNotNull { places.optJSONObject(it) }
                .firstOrNull { it.optInt("isCurrentLocation") == 1 } ?: places.getJSONObject(0)
        } else JSONObject(legacy ?: return null)
        val code = data.getInt("currentConditionCode")
        val temp = data.getDouble("currentTemp")
        if (temp !in 173.0..343.0 || code !in 200..804) return null
        val defaultClouds = when (code) {
            in 800..804 -> (code - 800) * 25
            771 -> 40
            else -> 100
        }
        Weather(data.getLong("timestamp"), (temp - 273.15).roundToInt(), code,
            data.optInt("cloudCover",defaultClouds).coerceIn(0,100),
            data.optInt("windSpeed").coerceIn(0,200), data.optLong("sunRise"),
            data.optLong("sunSet"), data.optDouble("latitude",0.0) < 0).takeIf { it.fresh(now) }
    } catch (_: Exception) { null }
}

class LakeWeatherReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val weather = readWeather(intent.getByteArrayExtra("WeatherGz"),
                    intent.getStringExtra("WeatherJson"), System.currentTimeMillis()/1000) ?: return@launch
                val prefs = context.getSharedPreferences(WEATHER,0)
                synchronized(prefs) {
                    if (weather.time >= (prefs.weather()?.time ?: 0))
                        prefs.edit().putString(REPORT,weather.encode()).apply()
                }
            } catch (_: RuntimeException) {
                // Ignore malformed extras from other broadcast senders.
            } finally { result.finish() }
        }
    }
}

private fun SharedPreferences.weather() =
    getString(REPORT,null)?.let { runCatching { Weather.decode(it) }.getOrNull() }

data class Lake(val phase: Scene, val season: Season, val weather: Weather?, val sunX: Int, val sunY: Int,
                val stargazing: Boolean = false) {
    val outside = phase == Scene.Day || phase == Scene.Dawn || (phase == Scene.Night && stargazing)
    val hot get() = phase == Scene.Day && (weather?.celsius ?: 0) >= 30 && !overcast
    val snow get() = weather?.sky == Sky.Snow
    val cold get() = snow || season == Season.Winter || (weather?.celsius ?: 20) <= 3
    val overcast = when(weather?.sky) {
        Sky.Rain, Sky.Snow, Sky.Storm, Sky.Fog -> true
        else -> (weather?.clouds ?: 0) >= 85
    }
    val fair = !cold && !overcast && (weather?.wind ?: 0) < 30
}

internal fun lakeAt(now: ZonedDateTime, report: Weather?): Lake {
    val time = now.toEpochSecond()
    val w = report?.takeIf { it.fresh(time) }
    val season = Season.entries[((now.monthValue % 12) / 3 + if (report?.south == true) 2 else 0) % 4]
    val day = now.toLocalDate()
    val start = day.atStartOfDay(now.zone).toEpochSecond()
    val end = day.plusDays(1).atStartOfDay(now.zone).toEpochSecond()
    val useSun = w != null && w.rise in start until end && w.set in (w.rise+1) until end
    val morning = when (season) { Season.Winter -> 8; Season.Summer -> 5; else -> 7 }
    val rise = if (useSun) w.rise else now.withHour(morning).withMinute(0).withSecond(0).toEpochSecond()
    val set = if (useSun) w.set else now.withHour(25-morning).withMinute(0).withSecond(0).toEpochSecond()
    val twilight = min(3600L, (set-rise)/4)
    val phase = when {
        time < rise-2100 || time >= set+2100 -> Scene.Night
        time < rise+twilight -> Scene.Dawn
        time >= set-twilight -> Scene.Dusk
        else -> Scene.Day
    }
    val fraction = ((time-rise).toDouble()/(set-rise)).coerceIn(0.0,1.0)
    val height = when (season) { Season.Winter -> 26; Season.Summer -> 46; else -> 36 }
    val stargazing = phase == Scene.Night && now.minute < 20 &&
        (w == null || (w.sky == Sky.Clear && w.wind < 20))
    return Lake(phase,season,w, (178+46*fraction).roundToInt(), (77-height*sin(PI*fraction)).roundToInt(),stargazing)
}

val LocalLake = staticCompositionLocalOf<Lake> { error("Missing lake") }

@Composable
fun rememberLake(): Lake {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(WEATHER,0) }
    var report by remember { mutableStateOf(prefs.weather()) }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, _ -> report = p.weather() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        report = prefs.weather()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            delay(15000)
        }
    }
    return lakeAt(now,report)
}
