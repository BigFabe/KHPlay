package de.khplay

import android.content.Intent
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream

class WeatherBroadcastTest {
    @Test fun breezyBroadcastReachesLake() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("lake_weather",0)
        val before = prefs.getString("report",null)
        val signal = CountDownLatch(1)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
            if (key == "report") signal.countDown()
        }
        val now = System.currentTimeMillis()/1000
        val data = """[{"timestamp":$now,"currentTemp":302,"currentConditionCode":800},
            {"timestamp":$now,"isCurrentLocation":1,"currentTemp":271,"currentConditionCode":600}]"""
        val payload = ByteArrayOutputStream().apply {
            GZIPOutputStream(this).use { it.write(data.toByteArray()) }
        }.toByteArray()
        val intent = Intent("nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER")
            .setPackage(context.packageName).putExtra("WeatherGz",payload)
        assertTrue(context.packageManager.queryBroadcastReceivers(intent,0).any { it.activityInfo.exported })
        prefs.registerOnSharedPreferenceChangeListener(listener)
        try {
            context.sendBroadcast(intent)
            assertTrue(signal.await(5,TimeUnit.SECONDS))
            val report = Weather.decode(prefs.getString("report",null)!!)
            assertEquals(-2,report.celsius)
            assertEquals(Sky.Snow,report.sky)
        } finally {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            prefs.edit().putString("report",before).commit()
        }
    }
}
