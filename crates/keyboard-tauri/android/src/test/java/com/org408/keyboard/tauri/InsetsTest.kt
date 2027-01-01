package com.org408.keyboard.tauri

import android.content.pm.PackageInfo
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
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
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
        SystemBars().also { it.bridge = bridge }.load()
        // What the decor view hands on, towards the WebView (AppCompat's own views in between are not the subject)
        val decor = activity.window.decorView as ViewGroup
        var seen: WindowInsetsCompat? = null
        ViewCompat.setOnApplyWindowInsetsListener(decor.getChildAt(0)) { _, insets -> insets.also { seen = it } }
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
    }
}
