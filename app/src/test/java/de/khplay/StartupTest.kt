package de.khplay

import org.junit.Assert.*
import org.junit.Test

class StartupTest {
    @Test fun startupReportKeepsRootCauseAndAppFrameWithoutExceptionMessages() {
        val cause = IllegalStateException("https://example.org/private")
        cause.stackTrace = Array(8) { StackTraceElement("android.view.Window", "open", "Window.java", it) } +
            StackTraceElement("de.khplay.MainActivity", "onCreate", "MainActivity.kt", 37)
        val text = startupTrace(RuntimeException("user info", cause))
        assertTrue(text.startsWith("java.lang.IllegalStateException"))
        assertTrue(text.contains("MainActivity.kt:37"))
        assertFalse(text.contains("user info"))
        assertFalse(text.contains("example.org"))
    }
}
