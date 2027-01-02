package com.org408.keyboard.tauri

import android.graphics.Color
import android.os.Build
import android.os.Looper
import android.view.View
import android.view.WindowManager.LayoutParams
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.tauri.plugin.PluginHandle
import app.tauri.plugin.PluginManager
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** What Tauri's hooks do to an activity: the first one, one created again, and a second window's */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34])
class KeyboardTauriPluginTest {
    private class Screen {
        val controller: ActivityController<AppCompatActivity> = Robolectric.buildActivity(AppCompatActivity::class.java)
        val activity: AppCompatActivity = controller.get()
        val webView: WebView

        init {
            activity.setTheme(androidx.appcompat.R.style.Theme_AppCompat)
            controller.create()
            webView = WebView(activity)
            activity.setContentView(webView)
        }

        val adjust get() = activity.window.attributes.softInputMode and LayoutParams.SOFT_INPUT_MASK_ADJUST
    }

    private fun plugin(screen: Screen, config: String) = KeyboardTauriPlugin(screen.activity).also {
        PluginHandle(PluginManager, "keyboard-tauri", it, config, ObjectMapper())
    }

    private val overlay = """{ "androidResize": "none" }"""

    @Test
    fun withoutConfigurationTheWindowKeepsItsMode() {
        val screen = Screen()
        val before = screen.adjust
        plugin(screen, "null").load(screen.webView)
        assertEquals(before, screen.adjust)
    }

    /** The veil behind the three buttons is the page's to do without only where it asked for the bars */
    @Test
    fun onlyPassthroughTakesTheVeilFromBehindTheButtons() {
        for (config in listOf("null", """{ "insetsHandling": "css" }""", """{ "insetsHandling": "disable" }""")) {
            val screen = Screen().also { it.activity.window.isNavigationBarContrastEnforced = true }
            plugin(screen, config).load(screen.webView)
            assertTrue(config, screen.activity.window.isNavigationBarContrastEnforced)
        }
        val first = Screen().also { it.activity.window.isNavigationBarContrastEnforced = true }
        val plugin = plugin(first, """{ "insetsHandling": "passthrough" }""")
        plugin.load(first.webView)
        assertFalse(first.activity.window.isNavigationBarContrastEnforced)

        first.controller.destroy()
        plugin.onDestroy(first.activity)
        val second = Screen().also { it.activity.window.isNavigationBarContrastEnforced = true }
        plugin.onWebViewHistoryChanged(second.webView)
        assertFalse(second.activity.window.isNavigationBarContrastEnforced)
    }

    /** Before Android 10 it is a color of the window; before Android 8 the buttons cannot be dark, and it has to stay */
    @Test
    @Config(sdk = [25, 28])
    @Suppress("DEPRECATION")
    fun beforeAndroid10TheVeilIsAColor() {
        val screen = Screen().also { it.activity.window.navigationBarColor = Color.WHITE }
        plugin(screen, """{ "insetsHandling": "passthrough" }""").load(screen.webView)
        val expected = if (Build.VERSION.SDK_INT >= 26) Color.TRANSPARENT else Color.WHITE
        assertEquals(expected, screen.activity.window.navigationBarColor)
    }

    @Test
    fun anActivityCreatedAgainIsSetUpToo() {
        val first = Screen()
        val plugin = plugin(first, overlay)
        plugin.load(first.webView)
        val expected = first.adjust
        assertTrue(expected != LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED)

        first.controller.destroy()
        plugin.onDestroy(first.activity)
        val second = Screen()
        plugin.onWebViewHistoryChanged(second.webView)
        assertEquals(expected, second.adjust)
    }

    @Test
    fun aSecondWindowDoesNotTakeThePluginFromTheFirst() {
        val first = Screen()
        val plugin = plugin(first, overlay)
        plugin.load(first.webView)
        val second = Screen()
        plugin.onWebViewHistoryChanged(second.webView)
        assertEquals(LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED, second.adjust)
    }

    @Test
    fun anotherPluginsListenerOnTheContentViewStays() {
        val screen = Screen()
        var called = false
        val content = screen.activity.findViewById<View>(android.R.id.content)
        ViewCompat.setOnApplyWindowInsetsListener(content) { _, insets -> insets.also { called = true } }
        plugin(screen, "null").load(screen.webView)
        ViewCompat.dispatchApplyWindowInsets(content, WindowInsetsCompat.Builder().build())
        assertTrue(called)
    }

    @Test
    fun eventsAreSentToTheWindowAsCapacitorSendsThem() {
        val screen = Screen()
        val bridge = Bridge(screen.activity, screen.webView, PluginConfig.parse("null"), false) { _, _ -> }
        bridge.triggerWindowJSEvent("keyboardWillShow", "{ 'keyboardHeight': 300 }")
        shadowOf(Looper.getMainLooper()).idle()
        val script = shadowOf(screen.webView).lastEvaluatedJavascript
        assertTrue(script, script.contains("initEvent('keyboardWillShow', false, false)"))
        assertTrue(script, script.contains("{ 'keyboardHeight': 300 }"))
    }
}
