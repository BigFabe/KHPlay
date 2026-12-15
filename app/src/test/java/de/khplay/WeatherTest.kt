package de.khplay

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.ZonedDateTime
import java.util.zip.GZIPOutputStream

class WeatherTest {
    private val morning = ZonedDateTime.parse("2026-12-15T10:23:00+01:00[Europe/Berlin]")
    private val now = morning.toEpochSecond()
    private val primary = """{"timestamp":$now,"currentTemp":302,"currentConditionCode":500}"""
    private val here = """{"timestamp":$now,"currentTemp":267,"currentConditionCode":800,
        "isCurrentLocation":1,"latitude":51.25,"location":"Private town","windSpeed":8.4,
        "sunRise":${now-7200},"sunSet":${now+19500}}"""

    private fun gzip(s: String) = ByteArrayOutputStream().apply {
        GZIPOutputStream(this).use { it.write(s.toByteArray()) }
    }.toByteArray()

    @Test fun currentLocationWinsAndDoesNotPersistCoordinates() {
        val w = readWeather(gzip("[$primary,$here]"),primary,now)!!
        assertEquals(-6,w.celsius)
        assertEquals(Sky.Clear,w.sky)
        assertEquals(8,w.wind)
        assertFalse(w.encode().contains("51.25"))
        assertFalse(w.encode().contains("Private"))
        assertEquals(w,Weather.decode(w.encode()))
        val scene = lakeAt(morning,w)
        assertEquals(Scene.Day,scene.phase)
        assertTrue(scene.cold && !scene.overcast && !scene.snow && scene.sunY>50)
    }

    @Test fun legacyAndFirstPlaceFallback() {
        val w = readWeather(null,primary,now)!!
        assertEquals(Sky.Rain,w.sky)
        assertEquals(w,readWeather(gzip("[$primary]"),null,now))
        assertTrue(lakeAt(morning,w).overcast)
    }

    @Test fun rejectsBadDataAndExpiresCachedReports() {
        assertNull(readWeather(gzip("[]"),null,now))
        assertNull(readWeather(byteArrayOf(5),null,now))
        assertNull(readWeather(gzip(" ".repeat(2200000)),null,now))
        assertNull(readWeather(null,"{}",now))
        assertNull(readWeather(null,here,now+10801))
        assertNull(readWeather(null,here,now-3600))
        assertNull(lakeAt(morning.plusHours(4),readWeather(null,here,now)).weather)
    }

    @Test fun sunTimesSeasonsAndHemisphere() {
        val w = readWeather(null,here,now)!!
        assertEquals(Scene.Dawn,lakeAt(morning,w.copy(rise=now-20)).phase)
        assertEquals(Scene.Dusk,lakeAt(morning,w.copy(set=now+1200)).phase)
        assertEquals(Scene.Night,lakeAt(morning,w.copy(set=now-3000)).phase)
        assertEquals(Season.Summer,lakeAt(morning,w.copy(south=true)).season)
        assertEquals(Season.Winter,lakeAt(morning,null).season)
        assertEquals(Season.Spring,lakeAt(morning.withMonth(3),null).season)
        assertEquals(Season.Autumn,lakeAt(morning.withMonth(10),null).season)
        assertTrue(lakeAt(morning,null).sunY>lakeAt(morning.withMonth(7),null).sunY)
    }

    @Test fun stargazingOnlyOnQuietClearNights() {
        val night = morning.withHour(23).withMinute(10)
        val w = readWeather(null,here,now)!!.copy(time=night.toEpochSecond())
        assertTrue(lakeAt(night,w).outside)
        assertFalse(lakeAt(night.withMinute(20),w).outside)
        assertFalse(lakeAt(night,w.copy(wind=36)).outside)
        assertFalse(lakeAt(night,w.copy(code=500)).outside)
        assertFalse(lakeAt(night,w.copy(clouds=65)).outside)
    }

    @Test fun weatherTypes() {
        val w = readWeather(null,here,now)!!
        for ((code,sky) in mapOf(600 to Sky.Snow, 741 to Sky.Fog, 771 to Sky.Wind, 211 to Sky.Storm)) {
            assertEquals(sky,w.copy(code=code).sky)
        }
        assertTrue(lakeAt(morning,w.copy(clouds=90)).overcast)
        assertTrue(lakeAt(morning,w.copy(celsius=34,south=true)).hot)
        assertFalse(lakeAt(morning,w.copy(celsius=34,south=true,clouds=95)).hot)
    }
}
