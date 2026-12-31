package app.zenta

// Pure sign-in logic for the alpha.7 fix build. No Android, no
// network, no real credentials: cookie-shape validation, sign-in
// navigation rules, the desktop-site fallback agent and the
// top-bar cutout rule are unit-testable with fixtures only.
//
// Configuration facts matched to Metrolist's proven LoginScreen
// (reviewed 2026-12-31): the sign-in WebView starts with the
// stock WebView user agent, exactly as Chromium reports it; the
// desktop-site agent is only a fallback for when YouTube Music
// tries to send the page to the Play Store app instead of the
// web player. Presenting a desktop Linux agent from the start
// (alpha.6) made the agent disagree with the WebView's own
// client hints and fingerprint, and Google refused the sign-in
// as an insecure browser.

/** What the sign-in WebView should do with a main-frame navigation. */
enum class SignInNavigation {
    /** Load it in the sign-in WebView. */
    Load,

    /** Load it in the main sign-in WebView (popup navigations). */
    LoadInMain,

    /** YouTube Music app redirect: reload as the desktop site. */
    DesktopSite,

    /** Refuse the navigation. */
    Block,
}

object SignInLogic {

    const val MUSIC_URL = "https://music.youtube.com"
    const val SIGN_IN_URL =
        "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"

    private val AuthCookieNames =
        listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID")

    /**
     * The agent Chromium sends for its own desktop-site mode:
     * the real engine and version, desktop platform, no mobile
     * marker. Used only by the Play Store redirect fallback,
     * never for the Google sign-in page itself.
     */
    fun desktopUserAgent(mobileUserAgent: String): String =
        mobileUserAgent
            .replaceFirst(Regex("""\([^)]*\)"""), "(X11; Linux x86_64)")
            .replace(Regex("""Version/\S+ """), "")
            .replace(" Mobile ", " ")

    /** True when a URL is the YouTube Music web player itself. */
    fun isMusicUrl(url: String?): Boolean {
        val parsed = parseHttps(url) ?: return false
        return parsed.host == "music.youtube.com"
    }

    /**
     * Navigation rule for the sign-in WebView, matched to
     * Metrolist: https only, no embedded credentials, standard
     * port; Play Store and app-intent redirects to the YouTube
     * Music app reload as the desktop site; everything else
     * (including regional Google account hosts and Workspace
     * identity providers) loads in place, and popup navigations
     * are routed back into the main WebView.
     */
    fun navigation(url: String, isPopup: Boolean): SignInNavigation {
        if (isPopup && url.equals("about:blank", ignoreCase = true)) {
            return SignInNavigation.Load
        }
        if (opensMusicApp(url)) return SignInNavigation.DesktopSite
        if (parseHttps(url) == null) return SignInNavigation.Block
        return if (isPopup) SignInNavigation.LoadInMain else SignInNavigation.Load
    }

    private fun opensMusicApp(url: String): Boolean =
        url.startsWith("https://play.google.com/store/", ignoreCase = true) ||
            url.startsWith("market://", ignoreCase = true) ||
            (url.startsWith("intent:", ignoreCase = true) &&
                "package=com.google.android.apps.youtube.music;" in url)

    private class HttpsUrl(val host: String)

    /** Strict https parse: scheme, host, no userinfo, port 443 or none. */
    private fun parseHttps(url: String?): HttpsUrl? {
        if (url.isNullOrBlank()) return null
        val rest = when {
            url.startsWith("https://", ignoreCase = true) -> url.substring(8)
            else -> return null
        }
        val authority = rest.substringBefore("/").substringBefore("?")
            .substringBefore("#")
        if (authority.isEmpty() || "@" in authority) return null
        val host = authority.substringBefore(":").lowercase()
        val port = authority.substringAfter(":", "")
        if (host.isEmpty() || host.any { it.isWhitespace() }) return null
        if (port.isNotEmpty() && port != "443") return null
        return HttpsUrl(host)
    }

    /**
     * A session cookie worth adopting carries a non-empty SAPISID
     * auth value (or its __Secure-1P / __Secure-3P siblings).
     */
    fun hasAuthCookie(cookie: String?): Boolean {
        if (cookie.isNullOrBlank()) return false
        val values = cookie.split(";").mapNotNull { part ->
            val name = part.substringBefore("=").trim()
            val value = part.substringAfter("=", "").trim()
            if (name.isEmpty()) null else name to value
        }.toMap()
        return AuthCookieNames.any { !values[it].isNullOrEmpty() }
    }

    /**
     * Normalise a pasted session cookie into one Cookie header
     * value, or null when it carries no SAPISID auth. Accepts a
     * plain header value, a "Cookie:" prefixed header, a paste
     * wrapped across lines, and a Netscape cookies.txt export
     * (youtube.com rows only). The value is a credential: callers
     * must never log it or show it after entry.
     */
    fun normalizePastedCookie(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val netscape = netscapeCookie(trimmed)
        val candidate = netscape ?: headerCookie(trimmed)
        val cleaned = candidate.trim().removeSuffix(";").trim()
        return cleaned.takeIf { hasAuthCookie(it) }
    }

    private fun headerCookie(input: String): String {
        val lines = input.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val joined = lines.joinToString("")
        val withoutPrefix = when {
            joined.startsWith("Cookie:", ignoreCase = true) ->
                joined.substring(7)
            else -> joined
        }
        return withoutPrefix.trim()
    }

    private fun netscapeCookie(input: String): String? {
        val pairs = mutableListOf<String>()
        var sawRow = false
        for (rawLine in input.lines()) {
            val line = rawLine.trim()
            if (line.count { it == '\t' } < 6) continue
            sawRow = true
            val fields = line.split("\t")
            val domain = fields.firstOrNull()
                ?.removePrefix("#HttpOnly_")
                ?.trim()
                ?.removePrefix(".")
                ?.lowercase()
                ?: continue
            if (domain != "youtube.com" && !domain.endsWith(".youtube.com")) {
                continue
            }
            val name = fields.getOrNull(fields.lastIndex - 1)?.trim().orEmpty()
            val value = fields.lastOrNull()?.trim().orEmpty()
            if (name.isNotEmpty() && value.isNotEmpty() &&
                name.none { it.isWhitespace() || it == ';' || it == '=' }
            ) {
                pairs.add("$name=$value")
            }
        }
        return if (sawRow && pairs.isNotEmpty()) pairs.joinToString("; ") else null
    }

    /**
     * Data-sync ids arrive as "channel||account" for brand
     * channels and "||account" for personal ones; the session
     * wants the first non-blank side, channel first.
     */
    fun sanitizeDataSyncId(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value == "null" || value == "undefined") {
            return null
        }
        return value.substringBefore("||").trim().ifBlank {
            value.substringAfter("||", "").trim()
        }.ifBlank { null }
    }

    /** A page-config value worth keeping: present and not a JS null. */
    fun configValue(raw: String?): String? =
        raw?.trim()?.takeUnless {
            it.isEmpty() || it == "null" || it == "undefined"
        }

    /**
     * Top-bar top padding in dp: the row sits just below
     * whichever is taller, the camera cutout or the status bar.
     * Alpha.7 added 12dp of breathing room and the row landed on
     * the pivot header; 4dp clears the cutout without the
     * overshoot. Immersive hides the status bar, but its inset
     * and the cutout inset still report, so the clock and
     * battery clear the notch on every device.
     */
    fun topBarTopPaddingDp(cutoutTopDp: Int, statusBarTopDp: Int): Int =
        maxOf(cutoutTopDp, statusBarTopDp, 0) + 4

    /**
     * Pivot header top padding in dp: the standing 64dp, pushed
     * down only when a tall cutout makes the top bar (top
     * padding plus its 30dp row and bottom padding) reach past
     * it, keeping 8dp between the top bar and the header. The
     * header never sits under the wordmark, clock or battery.
     */
    fun pivotHeaderTopPaddingDp(cutoutTopDp: Int, statusBarTopDp: Int): Int =
        maxOf(64, topBarTopPaddingDp(cutoutTopDp, statusBarTopDp) + 38)
}
