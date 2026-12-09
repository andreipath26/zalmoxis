package com.zalmoxis.app
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import org.json.JSONArray
import java.io.ByteArrayInputStream

/** JavaScript evaluation of one explicitly fetched HTML document. No live network, cookies,
 * filesystem or native bridge. External scripts and navigation are deliberately blocked. */
internal object ReachOfflineBrowser {
    suspend fun render(c: Context,url: String): ResearchResult {
        ReachPolicy.requirePublic(c)
        val bytes = GeneralWebResearch.download(url)
        return renderFetched(c,url,bytes.toString(Charsets.UTF_8),null)
    }
    suspend fun renderFetched(c: Context,url: String,html: String,bearer: String?): ResearchResult {
        ReachPolicy.requirePublic(c)
        val doc = org.jsoup.Jsoup.parse(html,url)
        // Preload at most two same-origin scripts via the guarded HTTP transport.
        var remaining = 262144
        for(script in doc.select("script[src]").take(2)) {
            val target=ReachBrowserNavigation.resolve(url,script.attr("src")) ?: continue
            if(remaining<=0 || script.attr("type")=="module") continue
            try {
                val code=GeneralWebResearch.download(target,bearer,allowScript=true).toString(Charsets.UTF_8)
                if(code.length<=remaining && !code.contains("</script",true)) {
                    script.removeAttr("src"); script.html(code); remaining-=code.length
                }
            } catch(e: kotlinx.coroutines.CancellationException) { throw e }
            catch(_: Exception) { /* unavailable script remains blocked */ }
        }
        doc.select("script[src],iframe,frame,object,embed,link,meta[http-equiv],base,form").remove()
        doc.head().prependElement("meta").attr("http-equiv","Content-Security-Policy")
            .attr("content","default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'none'; form-action 'none'; base-uri 'none'")
        val rendered = withTimeout(10000L) {
            withContext(Dispatchers.Main) {
                val view = WebView(c)
                try {
                    view.settings.apply {
                        javaScriptEnabled=true
                        blockNetworkLoads=true
                        allowFileAccess=false
                        allowContentAccess=false
                        domStorageEnabled=false
                        javaScriptCanOpenWindowsAutomatically=false
                        setSupportMultipleWindows(false)
                    }
                    suspendCancellableCoroutine<String> { continuation ->
                        view.webViewClient = object: WebViewClient() {
                            override fun shouldOverrideUrlLoading(v: WebView,request: WebResourceRequest)=true
                            override fun shouldInterceptRequest(v: WebView,request: WebResourceRequest): WebResourceResponse =
                                WebResourceResponse("text/plain","UTF-8",ByteArrayInputStream(ByteArray(0)))
                            override fun onPageFinished(v: WebView, address: String) {
                                v.evaluateJavascript("(function(){return (document.body.innerText||'').slice(0,16000)})()") { value ->
                                    if (continuation.isActive) continuation.resume(runCatching { JSONArray("["+value+"]").optString(0) }.getOrDefault(""))
                                }
                            }
                        }
                        view.loadDataWithBaseURL(null,doc.outerHtml(),"text/html","UTF-8",null)
                    }
                } finally { view.stopLoading(); view.destroy() }
            }
        }
        check(rendered.isNotBlank()) { "No text rendered; external scripts are blocked." }
        return ResearchResult(if(bearer==null) "bounded-js-render" else "authorized-js-render",url,url,doc.title().take(140),rendered,System.currentTimeMillis(),
            ReachPersistence.hash(rendered),html.toByteArray().size,rendered.length>=16000)
    }
}
