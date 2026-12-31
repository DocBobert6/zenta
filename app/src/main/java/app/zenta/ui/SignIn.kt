package app.zenta.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.zenta.account.AccountSync
import org.json.JSONObject

private const val MUSIC_URL = "https://music.youtube.com"
private const val SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"

/**
 * Desktop user agent, the Metrolist approach: Google refuses
 * sign-in from embedded WebViews that announce themselves as such,
 * so the WebView presents Chromium's desktop-site agent, keeping
 * the real engine and version.
 */
private fun desktopUserAgent(mobileUserAgent: String): String =
    mobileUserAgent
        .replaceFirst(Regex("""\([^)]*\)"""), "(X11; Linux x86_64)")
        .replace(Regex("""Version/\S+ """), "")
        .replace(" Mobile ", " ")
        .replace("; wv", "")

/** A session cookie worth adopting carries SAPISID auth. */
internal fun hasAuthCookie(cookie: String?): Boolean {
    if (cookie.isNullOrBlank()) return false
    val names = cookie.split(";").map { it.substringBefore("=").trim() }.toSet()
    return "SAPISID" in names || "__Secure-3PAPISID" in names ||
        "__Secure-1PAPISID" in names
}

/**
 * Google sign-in in a WebView on the real accounts.google.com
 * page. The user types their own credentials into Google's page;
 * Zenta never sees or handles them. When the flow lands back on
 * music.youtube.com with an auth cookie, the cookie is adopted
 * into the Keystore-encrypted session store and this closes.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SignInOverlay(accent: Color, onClose: () -> Unit) {
    val context = LocalContext.current
    var status by remember {
        mutableStateOf(
            "sign in on google's own page. zenta is an unofficial " +
                "client — using it may violate youtube's terms, and " +
                "the account risk is yours to accept. anonymous " +
                "mode stays fully usable without signing in.",
        )
    }
    var adopted by remember { mutableStateOf(false) }
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.userAgentString =
                desktopUserAgent(WebSettings.getDefaultUserAgent(context))
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (adopted || view == null) return
                    val host = runCatching {
                        android.net.Uri.parse(url).host
                    }.getOrNull()
                    if (host != "music.youtube.com") return
                    val cookie = CookieManager.getInstance()
                        .getCookie(MUSIC_URL)
                    if (!hasAuthCookie(cookie)) return
                    adopted = true
                    status = "signed in — syncing your library…"
                    // Visitor data and data-sync id from the page
                    // config, as Metrolist reads them. Values go
                    // straight into the encrypted bundle.
                    view.evaluateJavascript(
                        "(function(){var c=(window.yt&&window.yt.config_)||{};" +
                            "return JSON.stringify({v:c.VISITOR_DATA||''," +
                            "d:c.DATASYNC_ID||''});})()",
                    ) { raw ->
                        val parsed = runCatching {
                            JSONObject(
                                org.json.JSONTokener(raw).nextValue() as String,
                            )
                        }.getOrNull()
                        AccountSync.adoptSession(
                            cookie = cookie!!,
                            visitorData = parsed?.optString("v")
                                ?.ifBlank { null },
                            dataSyncId = parsed?.optString("d")
                                ?.ifBlank { null },
                        )
                        onClose()
                    }
                }
            }
            loadUrl(SIGN_IN_URL)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(ZentaTokens.Canvas),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "sign in",
                    color = ZentaTokens.Ink,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Light,
                    fontSize = 40.sp,
                )
                Text(
                    status,
                    color = ZentaTokens.Dim,
                    fontFamily = Selawik,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )
            }
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color(0x6B0C0C0E))
                    .clickable { onClose() }
                    .semantics { contentDescription = "Close sign in" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "×",
                    color = ZentaTokens.Ink,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Light,
                    fontSize = 24.sp,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
    }
}
