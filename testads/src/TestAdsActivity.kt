package app.adblocker.testads

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Loads one of Google's public sample ads next to ordinary content, and logs what happened to each. */
class TestAdsActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.webViewClient = WebViewClient()
        web.addJavascriptInterface(this, "native")
        web.clearCache(true)
        setContentView(web)
        val page = assets.open("page.html").bufferedReader().readText()
        web.loadDataWithBaseURL("https://example.com/", page, "text/html", "utf-8", null)
        thread {
            val result = try {
                val c = URL("https://example.com/").openConnection() as HttpURLConnection
                c.connectTimeout = 10_000
                c.readTimeout = 10_000
                "HTTP ${c.responseCode}"
            } catch (e: Exception) {
                e.toString()
            }
            report("content", result)
            runOnUiThread { web.postDelayed({ web.evaluateJavascript("show('content', ${quote(result)})", null) }, 500) }
        }
    }

    @JavascriptInterface
    fun report(what: String, result: String) {
        Log.i("TestAds", "$what: $result")
    }

    private fun quote(s: String) = org.json.JSONObject.quote(s)
}
