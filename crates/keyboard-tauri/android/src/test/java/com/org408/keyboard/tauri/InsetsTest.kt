package com.org408.keyboard.tauri

import android.content.pm.PackageInfo
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager.LayoutParams
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type
import com.getcapacitor.plugin.SystemBars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowWebView

/** What the page's view gets for the window's insets, through upstream's listener on a real decor view (Robolectric) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InsetsTest {
    private val bars = Insets.of(0, 60, 0, 126)
    private val keyboard = Insets.of(0, 0, 0, 883)

    private class Result(val padding: Insets, val insets: WindowInsetsCompat, val bridge: Bridge, val decorPadding: Insets)

    private fun webViewVersion(name: String) {
        ShadowWebView.setCurrentWebViewPackage(PackageInfo().apply { packageName = "com.google.android.webview"; versionName = name })
    }

    private fun apply(config: String, adjust: Int): Result = apply(
        config,
        adjust,
        false,
        WindowInsetsCompat.Builder()
            .setInsets(Type.statusBars(), Insets.of(0, bars.top, 0, 0))
            .setInsets(Type.navigationBars(), Insets.of(0, 0, 0, bars.bottom))
            .setInsets(Type.ime(), keyboard)
            .setVisible(Type.ime(), true)
            .build(),
    )

    private fun apply(config: String, adjust: Int, emulated: Boolean, insets: WindowInsetsCompat): Result {
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
        val activity = controller.get()
        activity.setTheme(androidx.appcompat.R.style.Theme_AppCompat)
        controller.create()
        val webView = WebView(activity)
        activity.setContentView(webView)
        controller.start().resume().visible() // attached, so that there are root insets
        activity.window.setSoftInputMode(adjust)

        val bridge = Bridge(activity, webView, PluginConfig.parse(config), emulated) { _, _ -> }
        SystemBars().also { it.bridge = bridge }.run {
            load()
            start()
        }
        // What the decor view hands on, towards the WebView (AppCompat's own views in between are not the subject)
        val decor = activity.window.decorView as ViewGroup
        var seen: WindowInsetsCompat? = null
        ViewCompat.setOnApplyWindowInsetsListener(decor.getChildAt(0)) { _, insets -> insets.also { seen = it } }
        shadowOf(Looper.getMainLooper()).idle() // the window's own first insets, which are none here
        ViewCompat.dispatchApplyWindowInsets(decor, insets)
        return Result(
            activity.findViewById<View>(android.R.id.content).let { Insets.of(it.paddingLeft, it.paddingTop, it.paddingRight, it.paddingBottom) },
            seen!!,
            bridge,
            Insets.of(decor.paddingLeft, decor.paddingTop, decor.paddingRight, decor.paddingBottom),
        )
    }

    private val cover = """{ "initialViewportFitValueHint": "cover" }"""

    @Test
    fun theKeyboardShrinksThePage() {
        webViewVersion("140.0.7339.207")
        val result = apply(cover, LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED)
        assertEquals(keyboard, result.padding)
        assertEquals(Insets.of(0, 60, 0, 0), result.insets.getInsets(Type.systemBars()))
    }

    @Test
    fun withAdjustNothingThePageKeepsItsSizeAndIsNotToldOfTheKeyboard() {
        webViewVersion("140.0.7339.207")
        val result = apply(cover, LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        assertEquals(Insets.NONE, result.padding)
        assertEquals(bars, result.insets.getInsets(Type.systemBars()))
        assertEquals(Insets.NONE, result.insets.getInsets(Type.ime()))
        assertFalse(result.insets.isVisible(Type.ime()))
    }

    @Test
    fun anOldWebViewIsPaddedForTheBars() {
        webViewVersion("139.0.0.0")
        val result = apply(cover, LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        assertEquals(bars, result.padding)
        assertEquals(Insets.NONE, result.insets.getInsets(Type.systemBars()))
        assertFalse(result.insets.isVisible(Type.ime()))
    }

    /** The decor view lays out the bars' backgrounds too: padded, it pushes them over the page */
    @Test
    fun theDecorViewItselfIsNotPadded() {
        webViewVersion("134.0.0.0")
        assertEquals(Insets.NONE, apply(cover, LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED).decorPadding)
    }

    @Test
    fun theHeightIsWhatTheKeyboardCoversOfThePage() {
        val none = """{ "androidResize": "none", "initialViewportFitValueHint": "cover" }"""
        // Robolectric's density is 1: 126px of bar are 126dp
        webViewVersion("134.0.0.0")
        assertEquals(883 - 126, apply(none, LayoutParams.SOFT_INPUT_ADJUST_NOTHING).bridge.coveredHeight(883))
        webViewVersion("140.0.7339.207")
        assertEquals(883, apply(none, LayoutParams.SOFT_INPUT_ADJUST_NOTHING).bridge.coveredHeight(883))
        // The page shrinks: upstream's number
        webViewVersion("134.0.0.0")
        assertEquals(883, apply(cover, LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED).bridge.coveredHeight(883))
    }

    @Test
    fun withoutViewportFitCoverThePageIsPadded() {
        webViewVersion("140.0.7339.207")
        val result = apply("null", LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED)
        assertEquals(Insets.of(0, 60, 0, 883), result.padding)
        assertEquals(Insets.NONE, result.insets.getInsets(Type.systemBars()))
    }

    @Test
    fun disableLeavesTheInsetsAlone() {
        webViewVersion("139.0.0.0")
        val result = apply("""{ "insetsHandling": "disable" }""", LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        assertTrue(result.insets.isVisible(Type.ime()))
    }

    private val passthrough = """{ "insetsHandling": "passthrough", "androidResize": "none" }"""
    private val withoutKeyboard = WindowInsetsCompat.Builder()
        .setInsets(Type.statusBars(), Insets.of(0, bars.top, 0, 0))
        .setInsets(Type.navigationBars(), Insets.of(0, 0, 0, bars.bottom))
        .build()

    /** What the page was last told, through the main thread the plugin posts it to */
    private fun variables(result: Result): String? {
        shadowOf(Looper.getMainLooper()).idle()
        return shadowOf(result.bridge.webView).lastEvaluatedJavascript
    }

    /** The page is never padded and always has the numbers, without `viewport-fit=cover` being known */
    @Test
    fun passthroughIsTheSameOnEveryWebView() {
        for (version in listOf("109.0.0.0", "139.0.0.0", "140.0.7339.207")) {
            webViewVersion(version)
            for (insets in listOf(withoutKeyboard, WindowInsetsCompat.Builder(withoutKeyboard).setInsets(Type.ime(), keyboard).setVisible(Type.ime(), true).build())) {
                val result = apply(passthrough, LayoutParams.SOFT_INPUT_ADJUST_NOTHING, false, insets)
                assertEquals(version, Insets.NONE, result.padding)
                assertEquals(version, Insets.NONE, result.decorPadding)
                assertEquals(version, bars, result.insets.getInsets(Type.systemBars()))
                assertEquals(version, Insets.NONE, result.insets.getInsets(Type.ime()))
                assertEquals(version, 883, result.bridge.coveredHeight(883))
                assertEquals(version, Bridge.safeAreaScript(bars, 1f), variables(result))
            }
        }
    }

    /** Where the page shrinks for the keyboard, it does so here too, and the bar below the keyboard is nobody's to clear */
    @Test
    fun passthroughStillShrinksThePageForTheKeyboard() {
        webViewVersion("134.0.0.0")
        val result = apply("""{ "insetsHandling": "passthrough" }""", LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED)
        assertEquals(keyboard, result.padding)
        assertEquals(Bridge.safeAreaScript(Insets.of(0, 60, 0, 0), 1f), variables(result))
    }

    /** A reload or another page starts without the variables: they come again, whatever its viewport tag says */
    @Test
    fun passthroughTellsEachNewDocument() {
        webViewVersion("134.0.0.0")
        val result = apply(passthrough, LayoutParams.SOFT_INPUT_ADJUST_NOTHING, false, withoutKeyboard)
        val page = shadowOf(result.bridge.webView)
        variables(result)
        result.bridge.onPageCommitVisible("http://tauri.localhost/")
        assertTrue(page.lastEvaluatedJavascript.contains("viewport-fit=cover"))
        page.lastEvaluatedJavascriptCallback.onReceiveValue("false")
        assertTrue(variables(result), variables(result)!!.contains("--safe-area-inset-top"))
    }

    /** A Pixel 6: 63px of bar are 24 CSS pixels, and 128px are 48.76, not 48 */
    @Test
    fun theVariablesAreNotCutToWholePixels() {
        val script = Bridge.safeAreaScript(Insets.of(0, 128, 0, 63), 2.625f)
        assertTrue(script, script.contains("'--safe-area-inset-top', '48.76"))
        assertTrue(script, script.contains("'--safe-area-inset-bottom', '24.0px'"))
        assertTrue(script, script.contains("'--safe-area-inset-left', '0.0px'"))
    }

    @Test
    fun onlyCssAndPassthroughSetTheVariables() {
        webViewVersion("134.0.0.0")
        assertNull(variables(apply(cover, LayoutParams.SOFT_INPUT_ADJUST_NOTHING)))
        // Upstream's: the page is padded, so there is nothing left to clear
        val css = apply("""{ "insetsHandling": "css", "initialViewportFitValueHint": "cover" }""", LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        assertEquals(bars, css.padding)
        assertTrue(variables(css)!!.contains("\"--safe-area-inset-top\", \"0px\""))
    }

    /** Before Android 11 the keyboard only shows as a larger system window inset, and only in an `adjustResize` window */
    @Test
    @Config(sdk = [29])
    @Suppress("DEPRECATION")
    fun beforeAndroid11TheOverlayIsEmulated() {
        webViewVersion("140.0.7339.207")
        val withKeyboard = WindowInsetsCompat.Builder().setSystemWindowInsets(keyboard).build()
        val shrunk = apply(cover, LayoutParams.SOFT_INPUT_ADJUST_RESIZE, false, withKeyboard)
        assertEquals(keyboard, shrunk.padding)

        val overlaid = apply(cover, LayoutParams.SOFT_INPUT_ADJUST_RESIZE, true, withKeyboard)
        assertEquals(Insets.NONE, overlaid.padding)
        assertEquals(Insets.NONE, overlaid.insets.systemWindowInsets)
        assertFalse(overlaid.insets.isVisible(Type.ime()))

        webViewVersion("109.0.0.0")
        val passedOn = apply(passthrough, LayoutParams.SOFT_INPUT_ADJUST_RESIZE, true, withKeyboard)
        assertEquals(Insets.NONE, passedOn.padding)
        assertEquals(Insets.NONE, passedOn.insets.systemWindowInsets)
        assertFalse(passedOn.insets.isVisible(Type.ime()))
    }
}
