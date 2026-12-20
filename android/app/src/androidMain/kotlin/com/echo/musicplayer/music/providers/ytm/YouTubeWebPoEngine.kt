package com.echo.musicplayer.music.providers.ytm

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.echo.musicplayer.core.DispatcherProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class WebPoSession(
    val visitorData: String,
    val sessionPoToken: String,
    val signatureTimestamp: Int,
    val userAgent: String,
    val clientName: String = InnerTubeClientManager.WEB_REMIX_CLIENT_NAME,
    val origin: String = "https://music.youtube.com"
)

interface YouTubeStreamCipherBridge {
    fun isSessionWarm(): Boolean = false
    suspend fun warmUp() {}
    suspend fun getSession(): WebPoSession?
    suspend fun mintContentToken(videoId: String): String?
    suspend fun decipherFormat(formatJson: JsonObject): String?
    fun invalidateSession()
}

/**
 * Clean-room offscreen Android WebView runtime that:
 * 1. Fetches & patches YouTube Music's dynamic `player_es6` script (`__gzDecipherJson`)
 * 2. Executes Google's BotGuard attestation (`/youtubei/v1/att/get` + `Waa/GenerateIT`) inside
 *    a real Chromium WebView origin (`https://music.youtube.com/robots.txt`)
 * 3. Keeps a warm `WebPO` minter ready to mint content-bound `&pot=` tokens (`videoId`) and
 *    decipher `signatureCipher` + `n` parameters in milliseconds for playback and downloads.
 */
class AndroidWebViewYouTubePoEngine(
    context: Context,
    private val httpClient: OkHttpClient,
    private val dispatchers: DispatcherProvider,
    private val musicBaseUrl: String = YouTubeMusicCatalogProvider.MUSIC_BASE_URL
) : YouTubeStreamCipherBridge {

    companion object {
        private const val TAG = "GrapheneWebPO"
        private const val VIRTUAL_PLAYER_PATH = "/__gz_player.js"
        private const val ROBOTS_PATH = "robots.txt"
        private const val INIT_TIMEOUT_MS = 12_000L
        private const val CALL_TIMEOUT_MS = 8_000L
        private const val FALLBACK_SESSION_TTL_MS = 3 * 60 * 60 * 1000L

        private val JS_URL_REGEX = Regex(""""jsUrl"\s*:\s*"([^"]+)"""")
        private val STS_REGEX = Regex("""signatureTimestamp\s*:\s*(\d+)""")
        private val ALR_ANCHOR_REGEX = Regex("""[a-zA-Z0-9_${'$'}]+\.set\(\s*["']alr["']\s*,\s*["']yes["']\s*\)""")
        private val FN_DECL_REGEX = Regex("""([a-zA-Z0-9_${'$'}]+)\s*=\s*function\s*\(""")
        private val NAMED_FN_DECL_REGEX = Regex("""function\s+([a-zA-Z0-9_${'$'}]+)\s*\(""")
        private val PS_CALL_REGEX = Regex("""([a-zA-Z0-9_${'$'}]+)\(\s*(\d+)\s*,\s*(\d+)\s*,\s*([a-zA-Z0-9_${'$'}]+)\s*\)""")
        private val SIG_FN_REGEX = Regex("""([a-zA-Z0-9_${'$'}]+)\s*=\s*function\(([a-zA-Z0-9_${'$'}]+)\)\s*\{\s*\2\s*=\s*\2\.split\(["']{2}\)\s*;([^}]+?\2\.join\(["']{2}\))\s*\}""")
        private val HELPER_OBJ_REF_REGEX = Regex("""([a-zA-Z0-9_${'$'}]+)\.[a-zA-Z0-9_${'$'}]+\(""")
        private val N_PARAM_GET_REGEX = Regex("""\.get\(["']n["']\)\)\s*&&\s*\(([a-zA-Z0-9_${'$'}]+)=([a-zA-Z0-9_${'$'}]+)(?:\[(\d+)\])?\(\1\)""")
    }

    private val appContext = context.applicationContext
    private val initMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val fastPlayerJsClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(4L, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(6L, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(4L, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(8L, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    private val pendingResults = ConcurrentHashMap<String, CompletableDeferred<String>>()

    @Volatile
    private var webView: WebView? = null

    @Volatile
    private var pageLoadedSignal: CompletableDeferred<Unit>? = null

    @Volatile
    private var activeSession: WebPoSession? = null

    @Volatile
    private var sessionExpiresAtMs: Long = 0L

    @Volatile
    private var cachedJsPath: String? = null

    @Volatile
    private var cachedPatchedPlayerBytes: ByteArray? = null

    @Volatile
    private var cachedSts: Int = 20788

    @Volatile
    private var webViewUa: String = ""

    override fun isSessionWarm(): Boolean {
        val current = activeSession ?: return false
        return System.currentTimeMillis() < sessionExpiresAtMs && webView != null
    }

    override suspend fun warmUp() {
        runCatching { getSession() }
    }

    override suspend fun getSession(): WebPoSession? {
        val current = activeSession
        val now = System.currentTimeMillis()
        if (current != null && now < sessionExpiresAtMs) {
            return current
        }
        return initMutex.withLock {
            val rechecked = activeSession
            val checkNow = System.currentTimeMillis()
            if (rechecked != null && checkNow < sessionExpiresAtMs) {
                return@withLock rechecked
            }
            initializeSessionLocked()
        }
    }

    override suspend fun mintContentToken(videoId: String): String? {
        val session = getSession() ?: return null
        val view = webView ?: return null
        val reqId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingResults[reqId] = deferred
        val jsCall = "window.__gzMintContent(${JSONObject.quote(reqId)}, ${JSONObject.quote(videoId)});"
        withContext(Dispatchers.Main.immediate) {
            view.evaluateJavascript(jsCall, null)
        }
        val raw = runCatching { withTimeout(CALL_TIMEOUT_MS) { deferred.await() } }
            .onFailure {
                pendingResults.remove(reqId)
                Log.w(TAG, "mintContentToken timeout/error for $videoId", it)
            }
            .getOrNull() ?: return null
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val err = obj["error"]?.jsonPrimitive?.content.orEmpty()
        if (err.isNotEmpty()) {
            Log.w(TAG, "mintContentToken failed for $videoId: $err (session=${session.visitorData.take(12)})")
            return null
        }
        return obj["pot"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
    }

    override suspend fun decipherFormat(formatJson: JsonObject): String? {
        getSession() ?: return null
        val view = webView ?: return null
        val reqId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingResults[reqId] = deferred
        val fmtLiteral = JSONObject.quote(formatJson.toString())
        val jsCall = "window.__gzDecipherCall(${JSONObject.quote(reqId)}, $fmtLiteral);"
        withContext(Dispatchers.Main.immediate) {
            view.evaluateJavascript(jsCall, null)
        }
        val raw = runCatching { withTimeout(CALL_TIMEOUT_MS) { deferred.await() } }
            .onFailure {
                pendingResults.remove(reqId)
                Log.w(TAG, "decipherFormat timeout/error", it)
            }
            .getOrNull() ?: return null
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val err = obj["error"]?.jsonPrimitive?.content.orEmpty()
        if (err.isNotEmpty()) {
            Log.w(TAG, "decipherFormat failed: $err")
            return null
        }
        return obj["url"]?.jsonPrimitive?.content?.takeIf { it.startsWith("https://") }
    }

    override fun invalidateSession() {
        activeSession = null
        sessionExpiresAtMs = 0L
        Log.d(TAG, "Invalidated cached WebPO session")
    }

    private suspend fun initializeSessionLocked(): WebPoSession? {
        val normalizedBase = if (musicBaseUrl.endsWith("/")) musicBaseUrl else "$musicBaseUrl/"
        val ua = withContext(Dispatchers.Main.immediate) { ensureWebViewCreated() }

        val playerPrepared = withContext(dispatchers.io) { preparePatchedPlayerJs(normalizedBase, ua) }
        if (!playerPrepared) {
            Log.w(TAG, "Proceeding with BotGuard attestation without patched player decipherer")
        }

        val pageReady = CompletableDeferred<Unit>()
        pageLoadedSignal = pageReady
        withContext(Dispatchers.Main.immediate) {
            val wv = webView ?: return@withContext
            wv.loadUrl("$normalizedBase$ROBOTS_PATH")
        }
        val loaded = runCatching { withTimeout(INIT_TIMEOUT_MS) { pageReady.await() } }.isSuccess
        if (!loaded) {
            Log.w(TAG, "Timed out loading $normalizedBase$ROBOTS_PATH in WebView")
            return null
        }

        val reqId = UUID.randomUUID().toString()
        val initDeferred = CompletableDeferred<String>()
        pendingResults[reqId] = initDeferred

        val bootstrapScript = buildBootstrapJs(reqId)
        withContext(Dispatchers.Main.immediate) {
            webView?.evaluateJavascript(bootstrapScript, null)
        }

        val rawResponse = runCatching { withTimeout(INIT_TIMEOUT_MS) { initDeferred.await() } }
            .onFailure {
                pendingResults.remove(reqId)
                Log.w(TAG, "BotGuard bootstrap timed out or failed", it)
            }
            .getOrNull() ?: return null

        val parsed = runCatching { json.parseToJsonElement(rawResponse).jsonObject }.getOrNull() ?: return null
        val err = parsed["error"]?.jsonPrimitive?.content.orEmpty()
        if (err.isNotEmpty()) {
            Log.w(TAG, "BotGuard bootstrap error: $err")
            return null
        }

        val visitorData = parsed["visitorData"]?.jsonPrimitive?.content.orEmpty()
        val potVd = parsed["potVd"]?.jsonPrimitive?.content.orEmpty()
        val ttlSec = parsed["ttlSec"]?.jsonPrimitive?.intOrNull ?: 21_600
        if (visitorData.isBlank() || potVd.isBlank()) {
            Log.w(TAG, "BotGuard returned blank visitorData or potVd")
            return null
        }

        val session = WebPoSession(
            visitorData = visitorData,
            sessionPoToken = potVd,
            signatureTimestamp = cachedSts,
            userAgent = ua,
            clientName = InnerTubeClientManager.WEB_REMIX_CLIENT_NAME,
            origin = normalizedBase.trimEnd('/')
        )
        val ttlMs = ((ttlSec.coerceIn(600, 28_800)) * 1000L) - 120_000L
        activeSession = session
        sessionExpiresAtMs = System.currentTimeMillis() + ttlMs.coerceAtLeast(FALLBACK_SESSION_TTL_MS / 2L)
        Log.d(TAG, "Initialized WebPO session (sts=${cachedSts}, ttlSec=$ttlSec)")
        return session
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWebViewCreated(): String {
        val existing = webView
        if (existing != null) {
            return webViewUa.ifBlank { existing.settings.userAgentString }
        }
        val created = WebView(appContext).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mediaPlaybackRequiresUserGesture = false
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(this, true)
            addJavascriptInterface(JsBridge(), "GrapheneBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val path = request?.url?.path ?: return null
                    if (path == VIRTUAL_PLAYER_PATH) {
                        val bytes = cachedPatchedPlayerBytes ?: return null
                        return WebResourceResponse(
                            "application/javascript",
                            "utf-8",
                            ByteArrayInputStream(bytes)
                        ).apply {
                            responseHeaders = mapOf(
                                "Access-Control-Allow-Origin" to "*",
                                "Cache-Control" to "no-store"
                            )
                        }
                    }
                    return null
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (url != null && url.contains(ROBOTS_PATH)) {
                        pageLoadedSignal?.complete(Unit)
                    }
                }
            }
        }
        val ua = created.settings.userAgentString.ifBlank { WebSettings.getDefaultUserAgent(appContext) }
        webViewUa = ua
        webView = created
        return ua
    }

    private fun preparePatchedPlayerJs(normalizedBase: String, userAgent: String): Boolean {
        if (cachedPatchedPlayerBytes != null && cachedJsPath != null) {
            return true
        }
        return runCatching {
            val homeReq = Request.Builder()
                .url(normalizedBase)
                .header("User-Agent", userAgent)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()
            val html = fastPlayerJsClient.newCall(homeReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "Failed fetching music home HTML: HTTP ${resp.code}")
                    return false
                }
                resp.body?.string().orEmpty()
            }
            val jsRel = JS_URL_REGEX.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (jsRel.isEmpty()) {
                Log.w(TAG, "Could not locate jsUrl in music home HTML")
                return false
            }

            val safeHash = jsRel.hashCode().toUInt().toString(16)
            val cacheFile = File(appContext.cacheDir, "ytm_player_v5_$safeHash.patched.js")
            val stsCacheFile = File(appContext.cacheDir, "ytm_player_v5_$safeHash.sts")
            if (cacheFile.exists() && cacheFile.length() > 100_000L && stsCacheFile.exists()) {
                val diskSts = stsCacheFile.readText().trim().toIntOrNull()
                if (diskSts != null && diskSts > 0) {
                    cachedJsPath = jsRel
                    cachedSts = diskSts
                    cachedPatchedPlayerBytes = cacheFile.readBytes()
                    return true
                }
            }

            val fullJsUrl = if (jsRel.startsWith("http")) jsRel else "${normalizedBase.trimEnd('/')}$jsRel"
            val jsReq = Request.Builder()
                .url(fullJsUrl)
                .header("User-Agent", userAgent)
                .build()
            val rawJs = fastPlayerJsClient.newCall(jsReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "Failed fetching player JS: HTTP ${resp.code}")
                    return false
                }
                resp.body?.string().orEmpty()
            }
            if (rawJs.length < 100_000) return false

            val sts = STS_REGEX.find(rawJs)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 20788
            cachedSts = sts
            val patchedJs = patchPlayerJs(rawJs) ?: buildFallbackDecipherScript(rawJs)
            if (patchedJs == null) {
                Log.w(TAG, "Failed patching player JS decipher anchors; BotGuard PoT minting remains enabled")
                return false
            }

            // Keep only the current patched script on disk
            appContext.cacheDir.listFiles { f -> f.name.startsWith("ytm_player_") }
                ?.forEach { if (it.name != cacheFile.name && it.name != stsCacheFile.name) it.delete() }
            cacheFile.writeText(patchedJs, Charsets.UTF_8)
            stsCacheFile.writeText(sts.toString(), Charsets.UTF_8)

            cachedJsPath = jsRel
            cachedSts = sts
            cachedPatchedPlayerBytes = patchedJs.toByteArray(Charsets.UTF_8)
            true
        }.getOrElse {
            Log.w(TAG, "preparePatchedPlayerJs failed", it)
            false
        }
    }

    internal fun patchPlayerJs(rawJs: String): String? {
        val jwAnchor = ALR_ANCHOR_REGEX.find(rawJs)?.range?.first ?: return null
        val jwPrefix = rawJs.substring((jwAnchor - 500).coerceAtLeast(0), jwAnchor)
        val jwFn = FN_DECL_REGEX.findAll(jwPrefix).lastOrNull()?.groupValues?.getOrNull(1)
            ?: NAMED_FN_DECL_REGEX.findAll(jwPrefix).lastOrNull()?.groupValues?.getOrNull(1)
            ?: return null

        val vlaAnchor = rawJs.indexOf("FORMAT_STREAM_TYPE_OTF")
        if (vlaAnchor < 0) return null
        val vlaSlice = rawJs.substring(vlaAnchor, (vlaAnchor + 2_400).coerceAtMost(rawJs.length))
        val psCall = PS_CALL_REGEX.findAll(vlaSlice).lastOrNull() ?: return null
        val psFn = psCall.groupValues[1]
        val psArg1 = psCall.groupValues[2]
        val psArg2 = psCall.groupValues[3]

        val tailIdx = findPlayerTailIndex(rawJs)
        if (tailIdx < 0) return null

        val (fallbackSigFn, fallbackNCmd) = extractFallbackDecipherSymbols(rawJs)
        val sigFallbackJs = buildSigFallbackJs(fallbackSigFn)
        val nFallbackJs = buildNFallbackJs(fallbackNCmd)

        val hook = """
            ;window.__gzDecipherFormat = function(fmt) {
              if (!fmt) return null;
              var p = {};
              try {
                if (fmt && (fmt.signatureCipher || fmt.cipher)) {
                  p = $psFn($psArg1, $psArg2, fmt) || {};
                }
              } catch (e) {}
              var entries = Object.entries(p || {});
              var rawUrl = '';
              var sp = '';
              for (var i = 0; i < entries.length; i++) {
                var k = entries[i][0];
                var v = entries[i][1];
                if (typeof v === 'string' && v.length > 0) {
                  if (v.indexOf('http') === 0 && !rawUrl) rawUrl = v;
                  else if (k !== 's' && v.indexOf('http') !== 0 && !sp) sp = v;
                }
              }
              if (!rawUrl) rawUrl = (fmt && fmt.url) ? fmt.url : '';
              if (!rawUrl) return null;
              if (!sp) sp = 'sig';
              var sig = (p && p.s) ? p.s : '';
              try {
                if (typeof $jwFn === 'function') {
                  var tb = $jwFn(rawUrl, sp, sig);
                  if (tb) {
                    var proto = Object.getPrototypeOf(tb);
                    var names = proto ? Object.getOwnPropertyNames(proto) : [];
                    for (var j = 0; j < names.length; j++) {
                      var fnName = names[j];
                      if (typeof tb[fnName] === 'function' && tb[fnName].length === 0) {
                        try {
                          var res = tb[fnName]();
                          if (typeof res === 'string' && res.indexOf('https://') === 0) {
                            var parsed = new URL(res);
                            parsed.searchParams.delete('alr');
                            return parsed.toString();
                          }
                        } catch (innerErr) {}
                      }
                    }
                  }
                }
              } catch (primaryErr) {}
              try {
                var fbUrl = (fmt && fmt.url) ? fmt.url : '';
                var fbSig = sig;
                var fbSp = sp;
                var cipher = (fmt && (fmt.signatureCipher || fmt.cipher)) || '';
                if (!fbUrl && cipher) {
                  var qp = new URLSearchParams(cipher);
                  fbUrl = qp.get('url') || '';
                  fbSig = qp.get('s') || fbSig;
                  fbSp = qp.get('sp') || fbSp || 'sig';
                }
                if (fbUrl) {
                  var parsedFb = new URL(fbUrl);
                  $sigFallbackJs
                  $nFallbackJs
                  parsedFb.searchParams.delete('alr');
                  if (!fbSig || parsedFb.searchParams.get(fbSp) || parsedFb.searchParams.get('sig') || parsedFb.searchParams.get('signature')) {
                    return parsedFb.toString();
                  }
                }
              } catch (fallbackErr) {}
              return null;
            };
        """.trimIndent()

        return buildString(rawJs.length + hook.length + 32) {
            append(rawJs, 0, tailIdx)
            append(hook)
            append(rawJs, tailIdx, rawJs.length)
        }
    }

    private fun findPlayerTailIndex(rawJs: String): Int {
        val tailMarkers = listOf(
            "})(_yt_player);",
            "}(this._yt_player));",
            "}(window._yt_player));",
            "}).call(this,_yt_player);",
            "}).call(this, _yt_player);"
        )
        val direct = tailMarkers.maxOfOrNull { rawJs.lastIndexOf(it) } ?: -1
        if (direct >= 0) return direct
        val tailWindowStart = (rawJs.length - 800).coerceAtLeast(0)
        val tailRegex = Regex("""\}\s*\)(?:\s*\.call\s*\([^)]{0,60}\)|\s*\([^)]{0,60}\))?\s*;?\s*$""")
        val match = tailRegex.findAll(rawJs.substring(tailWindowStart)).lastOrNull() ?: return -1
        return tailWindowStart + match.range.first
    }

    private fun extractFallbackDecipherSymbols(rawJs: String): Pair<String?, String> {
        val sigMatch = SIG_FN_REGEX.find(rawJs)
        val sigFnName = sigMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }

        var nCallExpr = ""
        val nMatch = N_PARAM_GET_REGEX.find(rawJs)
        if (nMatch != null) {
            val baseName = nMatch.groupValues[2]
            val idxStr = nMatch.groupValues[3]
            nCallExpr = if (idxStr.isNotEmpty()) {
                val arrMatch = Regex("""(?:var\s+|let\s+|const\s+)?${Regex.escape(baseName)}\s*=\s*\[([^\]]+)\]""").find(rawJs)
                val resolvedElem = arrMatch?.groupValues?.getOrNull(1)?.split(',')?.getOrNull(idxStr.toIntOrNull() ?: -1)?.trim()
                resolvedElem?.takeIf { it.isNotBlank() } ?: "$baseName[$idxStr]"
            } else {
                baseName
            }
        }
        return sigFnName to nCallExpr
    }

    private fun buildSigFallbackJs(sigFnName: String?): String =
        if (!sigFnName.isNullOrBlank()) {
            """
                if (fbSig && typeof $sigFnName === 'function') {
                  try {
                    parsedFb.searchParams.set(fbSp || 'sig', $sigFnName(fbSig));
                  } catch (e) {}
                }
            """.trimIndent()
        } else ""

    private fun buildNFallbackJs(nCallExpr: String): String =
        if (nCallExpr.isNotBlank()) {
            """
                if (typeof $nCallExpr === 'function') {
                  try {
                    var curN = parsedFb.searchParams.get('n');
                    if (curN) {
                      var nextN = $nCallExpr(curN);
                      if (typeof nextN === 'string' && nextN.length > 0 && nextN.indexOf('enhanced_except_') !== 0) {
                        parsedFb.searchParams.set('n', nextN);
                      }
                    }
                  } catch (e) {}
                }
            """.trimIndent()
        } else ""

    /**
     * Anchor-independent fallback injector that runs strictly inside `rawJs`'s own closure scope
     * (so inner helper variables remain defined) and exposes `window.__gzDecipherFormat`.
     */
    private fun buildFallbackDecipherScript(rawJs: String): String? {
        val (sigFnName, nCallExpr) = extractFallbackDecipherSymbols(rawJs)
        if (sigFnName.isNullOrBlank() && nCallExpr.isBlank()) {
            return null
        }

        // Never append outside the player script's IIFE closure, or inner symbols will throw ReferenceError.
        val tailIdx = findPlayerTailIndex(rawJs)
        if (tailIdx <= 0) {
            return null
        }

        val sigCheck = buildSigFallbackJs(sigFnName)
        val nCheck = buildNFallbackJs(nCallExpr)

        val hook = """
            ;window.__gzDecipherFormat = function(fmt) {
              if (!fmt) return null;
              var fbUrl = fmt.url || '';
              var fbSig = '';
              var fbSp = 'sig';
              var cipher = fmt.signatureCipher || fmt.cipher || '';
              if (!fbUrl && cipher) {
                var qp = new URLSearchParams(cipher);
                fbUrl = qp.get('url') || '';
                fbSig = qp.get('s') || '';
                fbSp = qp.get('sp') || 'sig';
              }
              if (!fbUrl) return null;
              var parsedFb = new URL(fbUrl);
              $sigCheck
              $nCheck
              parsedFb.searchParams.delete('alr');
              return parsedFb.toString();
            };
        """.trimIndent()

        return buildString(rawJs.length + hook.length + 32) {
            append(rawJs, 0, tailIdx)
            append(hook)
            append(rawJs, tailIdx, rawJs.length)
        }
    }

    private fun findBalancedFunctionEnd(source: String, startIdx: Int): Int {
        val openBrace = source.indexOf('{', startIdx)
        if (openBrace < 0) return -1
        var depth = 0
        var inSingle = false
        var inDouble = false
        var escaped = false
        var i = openBrace
        val limit = (openBrace + 16_000).coerceAtMost(source.length)
        while (i < limit) {
            val ch = source[i]
            if (escaped) {
                escaped = false
            } else if (ch == '\\' && (inSingle || inDouble)) {
                escaped = true
            } else if (ch == '\'' && !inDouble) {
                inSingle = !inSingle
            } else if (ch == '"' && !inSingle) {
                inDouble = !inDouble
            } else if (!inSingle && !inDouble) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) return i + 1
                }
            }
            i++
        }
        return -1
    }

    private fun buildBootstrapJs(reqId: String): String = """
        (async function() {
          var reqId = ${JSONObject.quote(reqId)};
          try {
            window._yt_player = window._yt_player || {};
            if (!window.__gzDecipherFormat && ${if (cachedPatchedPlayerBytes != null) "true" else "false"}) {
              await new Promise(function(resolve) {
                var s = document.createElement('script');
                s.src = '$VIRTUAL_PLAYER_PATH?t=' + Date.now();
                s.onload = resolve;
                s.onerror = resolve;
                (document.head || document.documentElement).appendChild(s);
              });
            }
            var toB64Url = function(u8) {
              var chars = [];
              for (var i = 0; i < u8.length; i++) chars.push(String.fromCharCode(u8[i]));
              return btoa(chars.join('')).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+${'$'}/, '');
            };
            var clientCtx = { clientName: 'WEB_REMIX', clientVersion: '1.20250310.01.00', hl: 'en', gl: 'US' };
            var vidRes = await fetch('/youtubei/v1/visitor_id?prettyPrint=false', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ context: { client: clientCtx } })
            });
            var vidJson = await vidRes.json();
            var vd = (vidJson && vidJson.responseContext && vidJson.responseContext.visitorData) ? vidJson.responseContext.visitorData : '';
            if (!vd) throw new Error('Empty visitorData');
            var vdDec = decodeURIComponent(vd);

            var attRes = await fetch('/youtubei/v1/att/get?prettyPrint=false', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json', 'X-Goog-Visitor-Id': vd },
              body: JSON.stringify({
                context: { client: { clientName: 'WEB_REMIX', clientVersion: '1.20250310.01.00', hl: 'en', gl: 'US', visitorData: vd } },
                engagementType: 'ENGAGEMENT_TYPE_UNBOUND'
              })
            });
            var attJson = await attRes.json();
            var bg = attJson && attJson.bgChallenge;
            if (!bg || !bg.interpreterUrl) throw new Error('Missing bgChallenge');
            var interpUrl = bg.interpreterUrl.privateDoNotAccessOrElseTrustedResourceUrlWrappedValue;
            if (!window[bg.globalName]) {
              await new Promise(function(resolve, reject) {
                var s = document.createElement('script');
                s.src = interpUrl.indexOf('//') === 0 ? ('https:' + interpUrl) : interpUrl;
                s.onload = resolve;
                s.onerror = function() { reject(new Error('BotGuard script load failed')); };
                (document.head || document.documentElement).appendChild(s);
              });
            }
            var snapFn = await new Promise(function(resolve) {
              window[bg.globalName].a(bg.program, function(u6) { resolve(u6); }, true, undefined, function() {}, [[], []]);
            });
            var webPoOutput = [];
            var bgResp = await new Promise(function(resolve) {
              snapFn(function(f) { resolve(f); }, [{}, undefined, webPoOutput, undefined]);
            });
            if (!webPoOutput[0] || !bgResp) throw new Error('BotGuard snapshot failed');

            var waaApiKey = '${YouTubeMusicCatalogProvider.WAA_API_KEY}';
            var waaReqKey = '${YouTubeMusicCatalogProvider.WAA_REQUEST_KEY}';
            if (!waaApiKey || !waaReqKey) throw new Error('Waa config keys not configured');
            var genRes = await fetch('https://jnn-pa.googleapis.com/${'$'}rpc/google.internal.waa.v1.Waa/GenerateIT', {
              method: 'POST',
              headers: {
                'Content-Type': 'application/json+protobuf',
                'X-Goog-Api-Key': waaApiKey,
                'X-User-Agent': 'grpc-web-javascript/0.1'
              },
              body: JSON.stringify([waaReqKey, bgResp])
            });
            var gen = await genRes.json();
            if (!gen || !gen[0]) throw new Error('GenerateIT returned empty');
            var bin = atob(gen[0].replace(/-/g, '+').replace(/_/g, '/'));
            var itBytes = new Uint8Array(bin.length);
            for (var k = 0; k < bin.length; k++) itBytes[k] = bin.charCodeAt(k);
            var minter = await webPoOutput[0](itBytes);
            window.__gzMinter = minter;

            var potVdRaw = await minter(new TextEncoder().encode(vdDec));
            var potVd = toB64Url(potVdRaw);

            window.__gzMintContent = async function(callId, videoId) {
              try {
                if (!window.__gzMinter) throw new Error('Minter unavailable');
                var raw = await window.__gzMinter(new TextEncoder().encode(videoId));
                var pot = toB64Url(raw);
                GrapheneBridge.onResult(callId, JSON.stringify({ pot: pot }));
              } catch (err) {
                GrapheneBridge.onResult(callId, JSON.stringify({ error: String(err) }));
              }
            };

            window.__gzDecipherCall = function(callId, fmtStr) {
              var parsedFmt = null;
              try {
                parsedFmt = JSON.parse(fmtStr);
                if (!window.__gzDecipherFormat) {
                  if (parsedFmt && parsedFmt.url) {
                    GrapheneBridge.onResult(callId, JSON.stringify({ url: parsedFmt.url }));
                    return;
                  }
                  GrapheneBridge.onResult(callId, JSON.stringify({ url: '' }));
                  return;
                }
                var url = null;
                try {
                  url = window.__gzDecipherFormat(parsedFmt);
                } catch (decipherErr) {
                  if (parsedFmt && parsedFmt.url && parsedFmt.url.indexOf('https://') === 0) {
                    GrapheneBridge.onResult(callId, JSON.stringify({ url: parsedFmt.url }));
                    return;
                  }
                  throw decipherErr;
                }
                GrapheneBridge.onResult(callId, JSON.stringify({ url: url || (parsedFmt && parsedFmt.url) || '' }));
              } catch (err) {
                if (parsedFmt && parsedFmt.url && parsedFmt.url.indexOf('https://') === 0) {
                  GrapheneBridge.onResult(callId, JSON.stringify({ url: parsedFmt.url }));
                } else {
                  GrapheneBridge.onResult(callId, JSON.stringify({ error: String(err) }));
                }
              }
            };

            GrapheneBridge.onResult(reqId, JSON.stringify({
              visitorData: vd,
              potVd: potVd,
              ttlSec: gen[1] || 21600
            }));
          } catch (err) {
            GrapheneBridge.onResult(reqId, JSON.stringify({ error: String(err) }));
          }
        })();
    """.trimIndent()

    private inner class JsBridge {
        @JavascriptInterface
        fun onResult(requestId: String, jsonPayload: String) {
            pendingResults.remove(requestId)?.complete(jsonPayload)
        }
    }
}
