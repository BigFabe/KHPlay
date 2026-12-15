package de.khplay

import androidx.compose.ui.res.stringResource

import android.annotation.SuppressLint
import android.webkit.*
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.*
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

// Keep site verification interactive. Only read public catalog pages on KHInsider.
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Lookup(url: String, catalogList: Boolean = false, background:Boolean=false, indicator:Boolean=true, forceReload:Boolean=false, onFailure: (() -> Unit)? = null, onDocument: (Document) -> Unit) {
    var verification by remember(url) { mutableStateOf(false) }
    var showVerification by remember(url) { mutableStateOf(false) }
    var failed by remember(url) { mutableStateOf(false) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val result by rememberUpdatedState(onDocument)
    LaunchedEffect(url,attempt,verification,showVerification) {
        if (!failed) {
            delay(if(verification) 60000 else 25000)
            failed = true
        }
    }
    if (failed || (background && verification)) {
        if (onFailure!=null) {
            LaunchedEffect(url) { onFailure() }
            return
        }
        TextButton(onClick = { failed=false; verification=false; showVerification=false; attempt++ }) { Text(stringResource(R.string.connection_error)) }
        return
    }
    if (!background && !verification && indicator) LoadingBar()
    else if (verification) {
        Row(Modifier.fillMaxWidth().background(panel)
            .clickable(role = Role.Button) { showVerification = !showVerification }
            .heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.VerifiedUser, null, tint = accent)
            Label(stringResource(if (showVerification) R.string.close else R.string.confirm_access),
                15, color = accent, lines = Int.MAX_VALUE, mod = Modifier.weight(1f))
            Icon(if (showVerification) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                null, tint = accent)
        }
    }
    key(url,attempt) {
        val modifier = if (verification && showVerification) Modifier.fillMaxWidth().height(420.dp)
            // Keep a measured WebView for loading without reserving space in the column.
            else Modifier.size(0.dp).requiredSize(1.dp).alpha(0f)
        SiteView(modifier, unavailable = { failed=true }) {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            if (url==FAVORITES || forceReload) settings.cacheMode=WebSettings.LOAD_NO_CACHE
            if (catalogList) settings.loadsImagesAutomatically=false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            setDownloadListener { _,_,_,_,_ -> }
            webViewClient = object : SiteClient({ failed=true }) {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    return request.isForMainFrame && (uri.scheme != "https" || uri.host != HOST ||
                        !(uri.path == android.net.Uri.parse(url).path || uri.path == "/search" || uri.path?.startsWith("/game-soundtracks/album/")==true ||
                          uri.path?.startsWith("/cdn-cgi/")==true) || uri.path?.endsWith(".mp3")==true)
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) failed = true
                }
                override fun onPageFinished(view: WebView, page: String) {
                    if (!page.startsWith("$BASE/")) return
                    if (page.startsWith("$BASE/forums/")) {
                        if (url==FAVORITES) result(Jsoup.parse("",FAVORITES)) else failed=true
                        return
                    }
                    // Only extract the member's album links from the favorites page.
                    val script = if (url==FAVORITES) """
                        (() => {
                          if(document.title.includes('Just a moment') || document.querySelector('#challenge-running,#challenge-form,#challenge-stage'))
                            return '<title>Just a moment</title>';
                          if(!document.querySelector('#pageContent')) return '<p>Unavailable</p>';
                          const table=document.createElement('table');
                          table.dataset.member=document.documentElement.dataset.siteAccount || 'guest';
                          for(const a of document.querySelectorAll('a[href*="/game-soundtracks/album/"]')) {
                            if(!a.innerText.trim()) continue;
                            const cell=table.insertRow().insertCell();
                            const link=document.createElement('a');
                            link.href=a.href; link.textContent=a.innerText;
                            cell.appendChild(link);
                            const row=a.closest('tr');
                            cell.dataset.added=row?.querySelector('[data-field=Added]')?.innerText?.trim() || '';
                            cell.dataset.id=row?.querySelector('[albumid]')?.getAttribute('albumid') || '';
                            const img=row?.querySelector('img');
                            if(img) { const i=document.createElement('img'); i.src=img.src; cell.appendChild(i); }
                          }
                          return table.outerHTML;
                        })()
                    """ else "document.documentElement.outerHTML"
                    view.evaluateJavascript(script) { value ->
                        if (value == "null") { failed=true; return@evaluateJavascript }
                        scope.launch {
                            val doc = withContext(Dispatchers.Default) {
                                runCatching { Jsoup.parse(JSONTokener(value).nextValue().toString(),page) }.getOrNull()
                            }
                            if (doc == null) {
                                failed = true
                                return@launch
                            }
                            if (doc.title().contains("Just a moment",true) || doc.selectFirst("#challenge-running, #challenge-form, #challenge-stage") != null) {
                                view.settings.loadsImagesAutomatically=true
                                verification=true
                            } else if (doc.selectFirst("#pageContent, #songlist, table, form[action=/search]") != null) {
                                result(doc)
                            } else failed=true
                        }
                    }
                }
            }
            loadUrl(url)
        }
    }
}
