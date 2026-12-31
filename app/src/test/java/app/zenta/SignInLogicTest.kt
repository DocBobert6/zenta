package app.zenta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Pure alpha.7 tests: sign-in navigation, cookie validation and
// the top-bar cutout rule. Fixtures only, no network, no real
// credentials — every cookie value below is invented.
class SignInLogicTest {

    @Test
    fun desktopAgentOnlyForFallback() {
        val stock = "Mozilla/5.0 (Linux; Android 16; Pixel 10a " +
            "Build/BP2A; wv) AppleWebKit/537.36 (KHTML, like " +
            "Gecko) Version/4.0 Chrome/140.0.0.0 Mobile " +
            "Safari/537.36"
        val desktop = SignInLogic.desktopUserAgent(stock)
        assertTrue(desktop.contains("(X11; Linux x86_64)"))
        assertTrue(desktop.contains("Chrome/140.0.0.0"))
        assertFalse(desktop.contains("Mobile"))
        assertFalse(desktop.contains("Version/"))
        assertFalse(desktop.contains("; wv"))
    }

    @Test
    fun navigationRules() {
        assertEquals(
            SignInNavigation.Load,
            SignInLogic.navigation(SignInLogic.SIGN_IN_URL, isPopup = false),
        )
        assertEquals(
            SignInNavigation.Load,
            SignInLogic.navigation(
                "https://accounts.google.co.uk/signin",
                isPopup = false,
            ),
        )
        assertEquals(
            SignInNavigation.LoadInMain,
            SignInLogic.navigation(
                "https://accounts.google.com/signin",
                isPopup = true,
            ),
        )
        assertEquals(
            SignInNavigation.Load,
            SignInLogic.navigation("about:blank", isPopup = true),
        )
        assertEquals(
            SignInNavigation.DesktopSite,
            SignInLogic.navigation(
                "https://play.google.com/store/apps/details?id=" +
                    "com.google.android.apps.youtube.music",
                isPopup = false,
            ),
        )
        assertEquals(
            SignInNavigation.DesktopSite,
            SignInLogic.navigation("market://details?id=x", isPopup = false),
        )
        assertEquals(
            SignInNavigation.DesktopSite,
            SignInLogic.navigation(
                "intent://music#Intent;package=" +
                    "com.google.android.apps.youtube.music;end",
                isPopup = false,
            ),
        )
        assertEquals(
            SignInNavigation.Block,
            SignInLogic.navigation(
                "http://accounts.google.com/signin",
                isPopup = false,
            ),
        )
        assertEquals(
            SignInNavigation.Block,
            SignInLogic.navigation(
                "https://user:pass@accounts.google.com/",
                isPopup = false,
            ),
        )
        assertEquals(
            SignInNavigation.Block,
            SignInLogic.navigation(
                "https://accounts.google.com:8443/",
                isPopup = false,
            ),
        )
        assertEquals(
            SignInNavigation.Block,
            SignInLogic.navigation("javascript:alert(1)", isPopup = false),
        )
    }

    @Test
    fun musicUrlCheck() {
        assertTrue(SignInLogic.isMusicUrl("https://music.youtube.com"))
        assertTrue(
            SignInLogic.isMusicUrl("https://music.youtube.com/watch?v=x"),
        )
        assertFalse(SignInLogic.isMusicUrl("https://www.youtube.com"))
        assertFalse(
            SignInLogic.isMusicUrl("https://music.youtube.com.evil.example"),
        )
        assertFalse(SignInLogic.isMusicUrl(null))
    }

    @Test
    fun authCookieNeedsNonEmptySapisid() {
        assertTrue(SignInLogic.hasAuthCookie("SID=a; SAPISID=b; HSID=c"))
        assertTrue(
            SignInLogic.hasAuthCookie("__Secure-3PAPISID=b; SID=a"),
        )
        assertTrue(
            SignInLogic.hasAuthCookie("__Secure-1PAPISID=b"),
        )
        assertFalse(SignInLogic.hasAuthCookie("SID=a; HSID=c"))
        assertFalse(SignInLogic.hasAuthCookie("SAPISID=; SID=a"))
        assertFalse(SignInLogic.hasAuthCookie("SAPISID"))
        assertFalse(SignInLogic.hasAuthCookie(""))
        assertFalse(SignInLogic.hasAuthCookie(null))
    }

    @Test
    fun pastedCookieNormalisation() {
        assertEquals(
            "SID=a; SAPISID=b",
            SignInLogic.normalizePastedCookie("  SID=a; SAPISID=b;  "),
        )
        assertEquals(
            "SID=a; SAPISID=b",
            SignInLogic.normalizePastedCookie("Cookie: SID=a; SAPISID=b"),
        )
        // Wrapped across lines mid-value.
        assertEquals(
            "SID=a; SAPISID=longvalue",
            SignInLogic.normalizePastedCookie("SID=a; SAPISID=long\nvalue"),
        )
        assertNull(SignInLogic.normalizePastedCookie("SID=a; HSID=c"))
        assertNull(SignInLogic.normalizePastedCookie(""))
        assertNull(SignInLogic.normalizePastedCookie("not a cookie"))
    }

    @Test
    fun pastedNetscapeExport() {
        val export = "# Netscape HTTP Cookie File\n" +
            ".youtube.com\tTRUE\t/\tTRUE\t1893456000\tSID\ta\n" +
            ".youtube.com\tTRUE\t/\tTRUE\t1893456000\tSAPISID\tb\n" +
            ".example.com\tTRUE\t/\tTRUE\t1893456000\tSAPISID\tevil\n"
        assertEquals(
            "SID=a; SAPISID=b",
            SignInLogic.normalizePastedCookie(export),
        )
        val noAuth = ".youtube.com\tTRUE\t/\tTRUE\t1893456000\tSID\ta\n"
        assertNull(SignInLogic.normalizePastedCookie(noAuth))
    }

    @Test
    fun dataSyncAndConfigValues() {
        assertEquals(
            "channel-id",
            SignInLogic.sanitizeDataSyncId("channel-id||account-id"),
        )
        assertEquals(
            "account-id",
            SignInLogic.sanitizeDataSyncId("||account-id"),
        )
        assertNull(SignInLogic.sanitizeDataSyncId(""))
        assertNull(SignInLogic.sanitizeDataSyncId("null"))
        assertNull(SignInLogic.configValue("undefined"))
        assertEquals("visitor", SignInLogic.configValue(" visitor "))
    }

    @Test
    fun topBarClearsCutout() {
        // No cutout, immersive: minimal padding only. Alpha.7
        // added 12dp and the row landed on the pivot header.
        assertEquals(4, SignInLogic.topBarTopPaddingDp(0, 0))
        // Cutout taller than the hidden status bar wins.
        assertEquals(32, SignInLogic.topBarTopPaddingDp(28, 0))
        assertEquals(32, SignInLogic.topBarTopPaddingDp(28, 24))
        // A taller status bar (bars summoned) wins instead.
        assertEquals(36, SignInLogic.topBarTopPaddingDp(28, 32))
        assertEquals(4, SignInLogic.topBarTopPaddingDp(-5, -1))
        // Header keeps its standing 64dp unless a tall cutout
        // pushes the top bar past it.
        assertEquals(64, SignInLogic.pivotHeaderTopPaddingDp(28, 24))
        assertEquals(64, SignInLogic.pivotHeaderTopPaddingDp(0, 0))
        assertEquals(82, SignInLogic.pivotHeaderTopPaddingDp(40, 24))
    }
}
