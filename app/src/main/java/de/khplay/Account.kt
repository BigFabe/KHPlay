package de.khplay

import androidx.compose.ui.res.stringResource

import android.annotation.SuppressLint
import android.webkit.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

const val FAVORITES = "$BASE/cp/favorites"
const val LOGIN = "$BASE/forums/login"

// The user signs in and manages membership on the original site.
// No JavaScript bridge, form access or password handling in this view.
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AccountPage(start:String,close:()->Unit,refresh:()->Unit) {
    var browser by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
            Action(Icons.Rounded.Close,stringResource(R.string.close),act=close)
            Column(Modifier.weight(1f)) {
                Label("KHInsider",17)
                Label(HOST,12,false,quiet)
            }
            TextButton(onClick=refresh) { Label(stringResource(R.string.load_likes),14,color=accent) }
        }
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error) TextButton(onClick={ error=false;browser?.reload() }) { Text(stringResource(R.string.retry)) }
        AndroidView(modifier=Modifier.weight(1f).fillMaxWidth(),factory={ context ->
            WebView(context).apply {
                browser=this
                settings.apply {
                    javaScriptEnabled=true
                    domStorageEnabled=true
                    allowFileAccess=false
                    allowContentAccess=false
                    mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
                }
                setDownloadListener { _,_,_,_,_ -> }
                webViewClient=object:WebViewClient() {
                    override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {
                        val uri=request.url
                        return request.isForMainFrame && (uri.scheme!="https" || uri.host!=HOST ||
                            uri.port !in listOf(-1,443) || uri.path.orEmpty().endsWith(".mp3",true))
                    }
                    override fun onPageFinished(view:WebView,url:String) {
                        loading=false
                        CookieManager.getInstance().flush()
                    }
                    override fun onReceivedError(view:WebView,request:WebResourceRequest,e:WebResourceError) {
                        if(request.isForMainFrame) error=true
                    }
                }
                loadUrl(start)
            }
        },onRelease={ it.stopLoading();it.destroy() })
    }
}

// Trigger the site's own control exactly once. Re-read the server's list after
// the request. A stale UI must never toggle an album in the wrong direction.
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ChangeFavorite(album:Album, add:Boolean, finish:()->Unit) {
    val page=if(add) album.url else FAVORITES
    var sent by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    fun complete() {
        if(!done) {
            done=true
            finish()
        }
    }
    LaunchedEffect(sent) {
        kotlinx.coroutines.delay(if(sent) 2800 else 18000)
        complete()
    }
    AndroidView(modifier=Modifier.size(1.dp),factory={ context ->
        WebView(context).apply {
            settings.javaScriptEnabled=true
            settings.domStorageEnabled=true
            settings.allowFileAccess=false
            settings.allowContentAccess=false
            settings.cacheMode=WebSettings.LOAD_NO_CACHE
            setDownloadListener { _,_,_,_,_ -> }
            webChromeClient=object:WebChromeClient() {
                override fun onJsConfirm(view:WebView,url:String,message:String,result:JsResult):Boolean {
                    if(sent && !add && url==FAVORITES && (message.contains("favor",true) || message.contains("remove",true))) result.confirm()
                    else result.cancel()
                    return true
                }
            }
            webViewClient=object:WebViewClient() {
                override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest) =
                    request.isForMainFrame && (request.url.scheme!="https" || request.url.host!=HOST)
                override fun onPageFinished(view:WebView,url:String) {
                    if(sent || done || url.substringBefore('?')!=page) return
                    val albumLink=org.json.JSONObject.quote(album.url)
                    sent=true
                    view.evaluateJavascript("""
                        (() => {
                            if(document.documentElement.dataset.siteAccount !== 'member') return false;
                            const root=document.querySelector('#pageContent');
                            if(!root) return false;
                            let target;
                            if ($add) {
                                target=Array.from(root.querySelectorAll('div,span,a,button')).reverse().find(el => {
                                    const t=el.textContent.replace(/\s+/g,' ').toLowerCase().trim();
                                    return el.getClientRects().length && t.length<60 && t.endsWith('add to favorites');
                                });
                            } else {
                                const row=Array.from(root.querySelectorAll('tr')).find(tr =>
                                    Array.from(tr.querySelectorAll('a[href]')).some(a=>a.href.split('?')[0]===$albumLink));
                                if(!row) return false;
                                target=row.querySelector('[title="Remove album from this list"], [alt="Remove album from this list"], [aria-label="Remove album from this list"]');
                                if(target) target=target.closest('button,input,a') || target.querySelector('button,input') || target;
                            }
                            if(!target) return false;
                            target.click();
                            return true;
                        })()
                    """) { if(it!="true") complete() }
                }
            }
            loadUrl(page)
        }
    },onRelease={it.stopLoading();it.destroy()})
}
