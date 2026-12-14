package de.khplay

import android.app.Application
import android.os.SystemClock
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Messages can contain account data or URLs. Only record code locations locally.
internal fun startupTrace(error: Throwable): String =
    generateSequence(error) { it.cause }.take(8).toList().asReversed().joinToString("\n\n") { cause ->
        val frames = cause.stackTrace
        val relevant = (frames.take(5) + frames.filter { it.className.startsWith("de.khplay.") }.take(3)).distinct()
        (listOf(cause.javaClass.name) + relevant.map { it.toString() }).joinToString("\n")
    }

class KHPlayApp : Application() {
    private val report by lazy { noBackupFilesDir.resolve("startup.txt") }

    override fun onCreate() {
        super.onCreate()
        val started = SystemClock.elapsedRealtime()
        val previous = Thread.getDefaultUncaughtExceptionHandler() ?: return
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                if (SystemClock.elapsedRealtime() - started < 30_000) {
                    runCatching { report.writeText(startupTrace(error).take(8192)) }
                }
            } finally {
                previous.uncaughtException(thread, error)
            }
        }
    }

    fun takeStartupReport(): String? = runCatching {
        if (!report.exists()) null else report.readText().also { report.delete() }
    }.getOrNull()
}

// A platform view can still display the report if Compose itself failed to start.
fun MainActivity.showStartupReport(trace: String, resume: () -> Unit) {
    val context = this
    val space = (24 * resources.displayMetrics.density).toInt()
    val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(space, 3 * space, space, 2 * space)
        addView(TextView(context).apply {
            textSize = 22f
            setText(R.string.startup_error)
        })
        addView(TextView(context).apply {
            setPadding(0, space, 0, space)
            setText(R.string.startup_info)
        })
        addView(Button(context).apply {
            setText(R.string.startup_continue)
            setOnClickListener { resume() }
        })
        addView(TextView(context).apply {
            setPadding(0, space, 0, 0)
            text = trace
            setTextIsSelectable(true)
        })
    }
    setContentView(ScrollView(context).apply { addView(content) })
}
