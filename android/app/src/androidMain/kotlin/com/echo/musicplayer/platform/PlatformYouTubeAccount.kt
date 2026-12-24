package com.echo.musicplayer.platform

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

actual object PlatformYouTubeAccountSession {
    private const val YTM_ORIGIN = "https://music.youtube.com"
    private const val YT_ORIGIN = "https://www.youtube.com"
    private const val GOOGLE_ORIGIN = "https://accounts.google.com"
    private const val META_FILE_NAME = "ytm_session_meta.json"

    internal const val LOGIN_START_URL =
        "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F"

    @Volatile
    private var appContext: Context? = null

    private val _accountState = MutableStateFlow(YouTubeAccountState())
    actual val accountState: StateFlow<YouTubeAccountState> = _accountState.asStateFlow()

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        refreshStateFromStore()
    }

    private fun metaFile(): File? {
        val ctx = appContext ?: return null
        return File(ctx.noBackupFilesDir, META_FILE_NAME)
    }

    internal fun refreshStateFromStore() {
        runCatching {
            val cookieStr = readCombinedCookieHeader().orEmpty()
            val hasAuthCookie = extractSapisid(cookieStr) != null
            val metaFile = metaFile()
            val savedJson = if (metaFile != null && metaFile.exists()) {
                runCatching { JSONObject(metaFile.readText()) }.getOrNull()
            } else null

            if (hasAuthCookie) {
                val label = savedJson?.optString("label").orEmpty().ifBlank { "YouTube Music Account" }
                val sub = savedJson?.optString("subtitle").orEmpty().ifBlank { "Session active on this device" }
                val ts = savedJson?.optLong("updatedAtMs", 0L)?.takeIf { it > 0L } ?: System.currentTimeMillis()
                _accountState.value = YouTubeAccountState(
                    isSignedIn = true,
                    accountLabel = label,
                    accountSubtitle = sub,
                    updatedAtMs = ts
                )
            } else {
                if (metaFile?.exists() == true) {
                    metaFile.delete()
                }
                _accountState.value = YouTubeAccountState()
            }
        }
    }

    internal fun markSignedIn(label: String, subtitle: String) {
        runCatching { CookieManager.getInstance().flush() }
        val cleanLabel = label.trim().ifBlank { "YouTube Music Account" }
        val cleanSub = subtitle.trim().ifBlank { "Session active on this device" }
        val now = System.currentTimeMillis()
        runCatching {
            val file = metaFile()
            if (file != null) {
                val obj = JSONObject().apply {
                    put("label", cleanLabel)
                    put("subtitle", cleanSub)
                    put("updatedAtMs", now)
                }
                file.writeText(obj.toString())
            }
        }
        _accountState.value = YouTubeAccountState(
            isSignedIn = true,
            accountLabel = cleanLabel,
            accountSubtitle = cleanSub,
            updatedAtMs = now
        )
    }

    actual fun signOut() {
        runCatching {
            val cm = CookieManager.getInstance()
            val origins = listOf(YTM_ORIGIN, YT_ORIGIN, GOOGLE_ORIGIN, "https://m.youtube.com")
            origins.forEach { origin ->
                val raw = cm.getCookie(origin).orEmpty()
                raw.split(";").forEach { part ->
                    val name = part.substringBefore("=").trim()
                    if (name.isNotEmpty()) {
                        cm.setCookie(origin, "$name=; Max-Age=0; path=/")
                    }
                }
            }
            cm.removeAllCookies(null)
            cm.flush()
        }
        runCatching {
            metaFile()?.let { if (it.exists()) it.delete() }
        }
        _accountState.value = YouTubeAccountState()
    }

    fun getAuthenticatedInnerTubeHeaders(): Map<String, String> {
        if (!_accountState.value.isSignedIn) return emptyMap()
        val cookieHeader = readCombinedCookieHeader() ?: return emptyMap()
        val sapisid = extractSapisid(cookieHeader) ?: return emptyMap()
        val timestampSec = (System.currentTimeMillis() / 1000L).toString()
        val hash = sha1Hex("$timestampSec $sapisid $YTM_ORIGIN") ?: return emptyMap()
        return mapOf(
            "Cookie" to cookieHeader,
            "Authorization" to "SAPISIDHASH ${timestampSec}_$hash",
            "X-Goog-AuthUser" to "0",
            "X-Origin" to YTM_ORIGIN
        )
    }

    private fun readCombinedCookieHeader(): String? {
        return runCatching {
            val cm = CookieManager.getInstance()
            val ytm = cm.getCookie(YTM_ORIGIN).orEmpty()
            val yt = cm.getCookie(YT_ORIGIN).orEmpty()
            when {
                ytm.isNotBlank() && yt.isNotBlank() -> mergeCookieStrings(ytm, yt)
                ytm.isNotBlank() -> ytm
                yt.isNotBlank() -> yt
                else -> null
            }
        }.getOrNull()
    }

    private fun mergeCookieStrings(primary: String, secondary: String): String {
        val map = linkedMapOf<String, String>()
        listOf(secondary, primary).forEach { raw ->
            raw.split(";").forEach { token ->
                val idx = token.indexOf('=')
                if (idx > 0) {
                    val key = token.substring(0, idx).trim()
                    val value = token.substring(idx + 1).trim()
                    if (key.isNotEmpty()) {
                        map[key] = value
                    }
                }
            }
        }
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    internal fun extractSapisid(cookieHeader: String): String? {
        if (cookieHeader.isBlank()) return null
        var sapisid: String? = null
        var secure3p: String? = null
        cookieHeader.split(";").forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val key = part.substring(0, idx).trim()
                val valStr = part.substring(idx + 1).trim()
                when (key) {
                    "SAPISID" -> if (valStr.isNotEmpty()) sapisid = valStr
                    "__Secure-3PAPISID" -> if (valStr.isNotEmpty()) secure3p = valStr
                }
            }
        }
        return sapisid ?: secure3p
    }

    private fun sha1Hex(input: String): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        digest.joinToString("") { "%02x".format(it) }
    }.getOrNull()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun PlatformYouTubeLoginDialog(
    onDismiss: () -> Unit,
    onSignedIn: (YouTubeAccountState) -> Unit
) {
    var pageLoading by remember { mutableStateOf(true) }
    var currentTitle by remember { mutableStateOf("Sign in to YouTube Music") }
    var capturedCompletion by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun tryFinalizeIfAuthenticated(view: WebView?, url: String?) {
        if (capturedCompletion || view == null) return
        val hostUrl = url.orEmpty()
        val isYouTubeHost = hostUrl.startsWith("https://music.youtube.com") ||
            hostUrl.startsWith("https://www.youtube.com")
        if (!isYouTubeHost) return

        val cm = CookieManager.getInstance()
        val cookies = cm.getCookie("https://music.youtube.com")
            ?: cm.getCookie("https://www.youtube.com")
            ?: ""
        if (PlatformYouTubeAccountSession.extractSapisid(cookies) == null) return

        capturedCompletion = true
        view.evaluateJavascript(
            "(function(){try{var img=document.querySelector('img#img[alt],button[aria-label*=\"Account\"]');return img?(img.getAttribute('alt')||img.getAttribute('aria-label')||''):'';}catch(e){return '';}})();"
        ) { rawResult ->
            val cleaned = rawResult
                ?.trim()
                ?.trim('"')
                ?.takeIf { it.isNotBlank() && it != "null" && it != "undefined" && it.length <= 48 }
                ?: "YouTube Music Account"
            PlatformYouTubeAccountSession.markSignedIn(
                label = cleaned,
                subtitle = "Session stored privately on device"
            )
            onSignedIn(PlatformYouTubeAccountSession.accountState.value)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF141216))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF2D2328))
                    .padding(horizontal = 14.dp.sdp, vertical = 10.dp.sdp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp.sdp)
            ) {
                val closeInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(36.dp.sdp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = null,
                            onClick = onDismiss
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close login",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp.sdp)
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color(0xFFADA5A9),
                    modifier = Modifier.size(15.dp.sdp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentTitle,
                        fontSize = 14.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "music.youtube.com • App-private session",
                        fontSize = 11.sp.ssp,
                        color = Color(0xFFADA5A9),
                        maxLines = 1
                    )
                }

                if (pageLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp.sdp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    val doneInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                            .clickable(
                                interactionSource = doneInteraction,
                                indication = null
                            ) {
                                PlatformYouTubeAccountSession.refreshStateFromStore()
                                val state = PlatformYouTubeAccountSession.accountState.value
                                if (state.isSignedIn) {
                                    onSignedIn(state)
                                } else {
                                    onDismiss()
                                }
                            }
                            .padding(horizontal = 12.dp.sdp, vertical = 6.dp.sdp)
                    ) {
                        Text(
                            text = "Done",
                            fontSize = 12.sp.ssp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(1.dp).background(Color(0xFF3F353A)).fillMaxWidth())

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

                        webChromeClient = object : WebChromeClient() {
                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                val clean = title?.trim().orEmpty()
                                if (clean.isNotEmpty()) {
                                    currentTitle = clean
                                }
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                pageLoading = true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                pageLoading = false
                                tryFinalizeIfAuthenticated(view, url)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = false
                        }

                        loadUrl(PlatformYouTubeAccountSession.LOGIN_START_URL)
                    }
                }
            )
        }
    }
}
