package com.journal.app.ui.chart

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.journal.app.domain.Candle
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ChartTrade(val direction: String, val entry: Double, val exit: Double?, val sl: Double?, val tp: Double?, val pnl: Double, val openedAt: Long, val closedAt: Long?)

@Serializable
private data class Payload(val candles: List<Candle>, val trade: ChartTrade?, val decimals: Int, val levels: Boolean, val visible: Int?)

@Serializable
data class TapEvent(val bar: Candle? = null, val near: Boolean = false)

/** Пули JS → Kotlin */
class ChartBridge(private val onTapJson: (String) -> Unit, private val onReadyCb: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @JavascriptInterface fun onTap(json: String) { main.post { onTapJson(json) } }
    @JavascriptInterface fun onReady() { main.post { onReadyCb() } }
}

private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

/** Чарти Lightweight Charts дар WebView (дороиҳои дохилӣ — бе шабака) */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ChartWebView(candles: List<Candle>, trade: ChartTrade?, decimals: Int, levels: Boolean, visible: Int?, fitKey: Any?, onTap: (TapEvent) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    val tapCb by rememberUpdatedState(onTap)
    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.allowFileAccess = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            setBackgroundColor(0xFF14171D.toInt())
            isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
            webViewClient = WebViewClient()
            addJavascriptInterface(ChartBridge({ s -> runCatching { json.decodeFromString(TapEvent.serializer(), s) }.getOrNull()?.let { tapCb(it) } }, { ready = true }), "Android")
            loadUrl("file:///android_asset/chart/index.html")
        }
    }
    DisposableEffect(Unit) { onDispose { web.destroy() } }
    var lastFit by remember { mutableStateOf<Any?>(Unit) }
    LaunchedEffect(ready, candles, trade, decimals, levels, visible, fitKey) {
        if (!ready) return@LaunchedEffect
        val p = json.encodeToString(Payload.serializer(), Payload(candles, trade, decimals, levels, visible))
        val fit = lastFit != fitKey
        lastFit = fitKey
        web.evaluateJavascript("window.setPayload(${org.json.JSONObject.quote(p)}, $fit)", null)
    }
    AndroidView(factory = { web }, modifier = modifier)
}
