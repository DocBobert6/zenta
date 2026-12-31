package app.zenta.ui

import android.annotation.SuppressLint
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.zenta.SignInLogic
import app.zenta.SignInNavigation
import app.zenta.account.AccountSync
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * WebSettings matched to Metrolist's proven sign-in configuration
 * (LoginScreen, reviewed 2026-12-31): JavaScript and DOM storage
 * on, mixed content and file/content access off, zoom supported
 * without on-screen controls, default cache, multiple windows
 * supported so Google popups can be routed back into the main
 * WebView. The user agent is the stock WebView agent, exactly as
 * Chromium reports it. Alpha.6 presented a desktop Linux agent
 * from the start; that agent disagreed with the WebView's own
 * client hints and fingerprint, and Google refused the sign-in
 * as an insecure browser. The desktop agent is now only the
 * fallback for a Play Store app redirect, as in Metrolist.
 */
@SuppressLint("SetJavaScriptEnabled")
private fun WebSettings.configureForSignIn(userAgent: String) {
    javaScriptEnabled = true
    domStorageEnabled = true
    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    allowFileAccess = false
    allowContentAccess = false
    setSupportZoom(true)
    builtInZoomControls = true
    displayZoomControls = false
    cacheMode = WebSettings.LOAD_DEFAULT
    setSupportMultipleWindows(true)
    userAgentString = userAgent
}

private fun WebView.disposeSignIn() {
    stopLoading()
    (parent as? ViewGroup)?.removeView(this)
    removeAllViews()
    destroy()
}

/**
 * Google sign-in in a WebView on the real accounts.google.com
 * page, continuing to music.youtube.com. The user types their
 * own credentials into Google's page; Zenta never sees or
 * handles them. When the flow lands back on music.youtube.com
 * with an auth cookie, the cookie bundle is adopted into the
 * Keystore-encrypted session store and this closes. A cookie
 * paste fallback sits behind the advanced toggle for when
 * Google refuses the WebView anyway.
 */
@Composable
fun SignInOverlay(
    accent: Color,
    startWithCookieImport: Boolean = false,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cookieMode by remember { mutableStateOf(startWithCookieImport) }
    var status by remember {
        mutableStateOf(
            "sign in on google's own page. zenta is an unofficial " +
                "client — using it may violate youtube's terms, and " +
                "the account risk is yours to accept. anonymous " +
                "mode stays fully usable without signing in.",
        )
    }
    var adopting by remember { mutableStateOf(false) }
    val popups = remember { mutableSetOf<WebView>() }

    // Poll the music page config for visitor data and the
    // data-sync id, as Metrolist does: sign-in can land on
    // music.youtube.com before its inline scripts have set the
    // whole config. Values go straight into the encrypted
    // bundle; nothing here is logged or displayed. If visitor
    // data never arrives the cookie alone still signs in, so
    // the poll gives up and adopts rather than stranding the
    // user on a signed-in page.
    fun adoptFromMusicPage(webView: WebView) {
        if (adopting) return
        val cookie = CookieManager.getInstance()
            .getCookie(SignInLogic.MUSIC_URL)
        if (!SignInLogic.hasAuthCookie(cookie)) return
        adopting = true
        status = "signed in — syncing your library…"
        scope.launch {
            var visitorData: String? = null
            var dataSyncId: String? = null
            repeat(40) {
                if (visitorData != null) return@repeat
                if (!SignInLogic.isMusicUrl(webView.url)) return@repeat
                val config = readPageConfig(webView)
                visitorData = SignInLogic.configValue(config?.optString("v"))
                dataSyncId = SignInLogic.sanitizeDataSyncId(
                    config?.optString("d"),
                )
                if (visitorData == null) delay(250L)
            }
            AccountSync.adoptSession(
                cookie = cookie!!,
                visitorData = visitorData,
                dataSyncId = dataSyncId,
            )
            onClose()
        }
    }

    fun loadDesktopSite(webView: WebView) {
        val desktop = SignInLogic.desktopUserAgent(
            WebSettings.getDefaultUserAgent(context),
        )
        if (webView.settings.userAgentString == desktop) {
            status = "youtube music keeps sending this page to its " +
                "app instead of the web player. close this and " +
                "try sign in again, or use the cookie fallback below."
            return
        }
        webView.settings.userAgentString = desktop
        webView.loadUrl(SignInLogic.MUSIC_URL)
    }

    val webView = remember {
        WebView(context).apply {
            settings.configureForSignIn(
                WebSettings.getDefaultUserAgent(context),
            )
            CookieManager.getInstance().setAcceptCookie(true)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (view != null && SignInLogic.isMusicUrl(url)) {
                        adoptFromMusicPage(view)
                    }
                }

                override fun doUpdateVisitedHistory(
                    view: WebView?,
                    url: String?,
                    isReload: Boolean,
                ) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    // In-page navigation into YouTube Music may
                    // never finish a full page load.
                    if (view != null && SignInLogic.isMusicUrl(url)) {
                        adoptFromMusicPage(view)
                    }
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    if (view == null || request?.isForMainFrame != true) {
                        return false
                    }
                    return when (
                        SignInLogic.navigation(
                            request.url.toString(),
                            isPopup = false,
                        )
                    ) {
                        SignInNavigation.Load -> false
                        SignInNavigation.DesktopSite -> {
                            loadDesktopSite(view)
                            true
                        }
                        else -> true
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?,
                ): Boolean {
                    val parent = view ?: return false
                    val transport = resultMsg?.obj
                        as? WebView.WebViewTransport ?: return false
                    val popup = WebView(parent.context).apply {
                        settings.configureForSignIn(
                            parent.settings.userAgentString,
                        )
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(
                                popupView: WebView?,
                                url: String?,
                                favicon: android.graphics.Bitmap?,
                            ) {
                                super.onPageStarted(popupView, url, favicon)
                                if (popupView != null && url != null) {
                                    routePopup(parent, popupView, url, popups) {
                                        loadDesktopSite(parent)
                                    }
                                }
                            }

                            override fun shouldOverrideUrlLoading(
                                popupView: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                if (popupView == null ||
                                    request?.isForMainFrame != true
                                ) {
                                    return false
                                }
                                return routePopup(
                                    parent,
                                    popupView,
                                    request.url.toString(),
                                    popups,
                                ) { loadDesktopSite(parent) }
                            }
                        }
                    }
                    popups += popup
                    transport.webView = popup
                    resultMsg.sendToTarget()
                    return true
                }
            }
            loadUrl(SignInLogic.SIGN_IN_URL)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            popups.toList().forEach { it.disposeSignIn() }
            popups.clear()
            webView.disposeSignIn()
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(ZentaTokens.Canvas)
            .imePadding(),
    ) {
        SignInHeader(status = status, onClose = onClose)
        Row(
            Modifier.padding(start = 22.dp, end = 22.dp, bottom = 10.dp),
        ) {
            AccountPill(
                label = if (cookieMode) {
                    "back to google sign in"
                } else {
                    "paste a session cookie instead (advanced)"
                },
                accent = accent,
                filled = false,
            ) { cookieMode = !cookieMode }
        }
        if (cookieMode) {
            CookieImportForm(
                accent = accent,
                onAdopted = onClose,
            )
        } else {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SignInHeader(status: String, onClose: () -> Unit) {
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
}

/** Route a popup navigation into the main sign-in WebView. */
private fun routePopup(
    parent: WebView,
    popup: WebView,
    url: String,
    popups: MutableSet<WebView>,
    onDesktopSite: () -> Unit,
): Boolean =
    when (SignInLogic.navigation(url, isPopup = true)) {
        SignInNavigation.Load -> false
        SignInNavigation.LoadInMain -> {
            parent.loadUrl(url)
            if (popups.remove(popup)) popup.disposeSignIn()
            true
        }
        SignInNavigation.DesktopSite -> {
            onDesktopSite()
            if (popups.remove(popup)) popup.disposeSignIn()
            true
        }
        SignInNavigation.Block -> {
            if (popups.remove(popup)) popup.disposeSignIn()
            true
        }
    }

/** Visitor data and data-sync id from the music page config. */
private suspend fun readPageConfig(webView: WebView): JSONObject? =
    suspendCancellableCoroutine { continuation ->
        webView.evaluateJavascript(
            "(function(){if(window.location.origin!==" +
                "'https://music.youtube.com'||" +
                "document.readyState==='loading')return null;" +
                "var c=(window.yt&&window.yt.config_)||{};" +
                "return JSON.stringify({v:c.VISITOR_DATA||''," +
                "d:c.DATASYNC_ID||''});})()",
        ) { raw ->
            val parsed = runCatching {
                JSONObject(
                    org.json.JSONTokener(raw).nextValue() as String,
                )
            }.getOrNull()
            if (continuation.isActive) continuation.resume(parsed)
        }
    }

/**
 * Cookie import fallback, the Metrolist token-login idea in
 * Zenta's own form: paste a YouTube Music session cookie, it is
 * validated for SAPISID auth and stored through the same
 * Keystore-encrypted path as WebView sign-in. The field is
 * masked, the value is never logged and never shown again
 * after entry, and it is cleared from the field on submit.
 */
@Composable
private fun CookieImportForm(accent: Color, onAdopted: () -> Unit) {
    var pasted by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp),
    ) {
        Text(
            "advanced fallback — only if google sign in refuses " +
                "this browser. a session cookie is a credential: " +
                "anyone who has it can act as your youtube " +
                "account, so never share it and never paste it " +
                "anywhere else. zenta encrypts it on this device " +
                "and never shows it again.",
            color = Color(0xFFFFB03A),
            fontFamily = Selawik,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "getting one on a phone is awkward, honestly. sign " +
                "in to music.youtube.com in firefox for android, " +
                "add a cookie-editor extension you trust from " +
                "addons.mozilla.org, open it on music.youtube.com " +
                "and copy the cookie header — or export " +
                "cookies.txt and paste the whole export here. " +
                "either way it must include SAPISID. if that " +
                "sounds like too much, go back to google sign in " +
                "above; this is only a fallback.",
            color = ZentaTokens.Dim,
            fontFamily = Selawik,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 130.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF121214))
                .border(1.dp, ZentaTokens.Line, RoundedCornerShape(14.dp))
                .padding(14.dp),
        ) {
            if (pasted.isEmpty()) {
                Text(
                    "paste session cookie",
                    color = ZentaTokens.Faint,
                    fontFamily = Selawik,
                    fontSize = 15.sp,
                )
            }
            BasicTextField(
                value = pasted,
                onValueChange = {
                    pasted = it
                    error = null
                },
                textStyle = TextStyle(
                    color = ZentaTokens.Ink,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                ),
                cursorBrush = SolidColor(accent),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Session cookie"
                    },
            )
        }
        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                error!!,
                color = Color(0xFFFF4A3D),
                fontFamily = Selawik,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
        Spacer(Modifier.height(18.dp))
        AccountPill(
            label = "use this cookie",
            accent = accent,
            filled = true,
        ) {
            val normalized = SignInLogic.normalizePastedCookie(pasted)
            pasted = ""
            if (normalized == null) {
                error = "that paste has no SAPISID auth cookie in " +
                    "it, so it cannot sign in. copy the full " +
                    "cookie header from music.youtube.com — it " +
                    "must include SAPISID — and paste it again."
            } else {
                AccountSync.adoptSession(
                    cookie = normalized,
                    visitorData = null,
                    dataSyncId = null,
                )
                onAdopted()
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "cookie sign in carries no channel choice: it signs " +
                "in as the account's default youtube channel. " +
                "signing out wipes the encrypted cookie from " +
                "this device.",
            color = ZentaTokens.Faint,
            fontFamily = Selawik,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(30.dp))
    }
}
