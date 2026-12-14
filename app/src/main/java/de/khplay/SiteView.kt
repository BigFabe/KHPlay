package de.khplay

import android.util.Log
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

// A missing or updating system WebView must only affect the requested page.
@Composable
fun SiteView(modifier: Modifier, unavailable: () -> Unit, configure: WebView.() -> Unit) {
    AndroidView<View>(modifier = modifier, factory = { context ->
        try {
            WebView(context).apply(configure)
        } catch (e: RuntimeException) {
            Log.w("KHPlay", "Cannot start WebView", e)
            unavailable()
            View(context)
        }
    }, onRelease = { (it as? WebView)?.destroy() })
}

open class SiteClient(private val unavailable: () -> Unit) : WebViewClient() {
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        unavailable()
        return true
    }
}
