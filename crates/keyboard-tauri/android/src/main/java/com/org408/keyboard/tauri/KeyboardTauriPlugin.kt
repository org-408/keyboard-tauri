package com.org408.keyboard.tauri

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.view.Window
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import app.tauri.annotation.Command
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.Plugin
import com.capacitorjs.plugins.keyboard.KeyboardPlugin
import com.getcapacitor.plugin.SystemBars

// The Tauri plugin around upstream's two Capacitor plugins: KeyboardPlugin (@capacitor/keyboard) and the insets half of
// SystemBars (@capacitor/android). They are upstream's except for the imports and the lines marked "keyboard-tauri"; what
// they expect of Capacitor is in Bridge.java and its neighbours. This class has the commands and turns Tauri's hooks into
// Capacitor's. `registerListener` and `removeListener` come from Tauri's Plugin class.
@TauriPlugin
class KeyboardTauriPlugin(activity: Activity) : Plugin(activity) {
    /** Upstream's plugins on one activity and its WebView */
    private class Attached(val bridge: Bridge) {
        val systemBars = SystemBars().also { it.bridge = bridge }
        val keyboard = KeyboardPlugin().also { it.bridge = bridge }

        fun load() {
            systemBars.load()
            systemBars.start()
            keyboard.load()
        }
    }

    private var attached: Attached? = null

    /** Called when the WebView is created, on the main thread, after it became the activity's content view */
    override fun load(webView: WebView) {
        super.load(webView)
        attach(webView)
    }

    /**
     * The only hook every document passes: the WebView's doUpdateVisitedHistory, when a navigation commits.
     * - Tauri has no onPageCommitVisible. Chromium makes that one from the same commit and a visual state callback
     *   (AwWebContentsObserver.PageCommitVisibleCallback), so the same is done here. It also runs for pushState, where
     *   upstream's does not; SystemBars only looks at the page's viewport tag again.
     * - Android may create the activity again (a configuration change the manifest does not list). Tauri then makes a new
     *   WebView but does not call `load` again: a WebView we do not know, after our activity is gone, is that one.
     */
    override fun onWebViewHistoryChanged(webView: WebView) {
        super.onWebViewHistoryChanged(webView)
        if (attached?.bridge?.activity?.isDestroyed != false) attach(webView)
        val bridge = attached?.bridge ?: return
        if (bridge.webView !== webView) return
        webView.postVisualStateCallback(
            0,
            object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) = bridge.onPageCommitVisible(webView.url)
            },
        )
    }

    override fun onDestroy(activity: AppCompatActivity) {
        // Called for every activity of the app
        if (attached?.bridge?.activity === activity) attached?.keyboard?.destroy()
        super.onDestroy(activity)
    }

    private fun attach(webView: WebView) {
        val activity = webView.context as? AppCompatActivity ?: return
        val config = PluginConfig.parse(handle!!.config)
        val overlay = KeyboardOverlay.plan(config, Build.VERSION.SDK_INT)
        overlay.adjust?.let {
            val window = activity.window
            window.setSoftInputMode(KeyboardOverlay.softInputMode(window.attributes.softInputMode, it))
        }
        if (config.getString("insetsHandling", "native") == "passthrough") showPageBehindButtons(activity.window)
        val bridge = Bridge(activity, webView, config, overlay.emulated) { event, data ->
            trigger(event, app.tauri.plugin.JSObject(data.toString()))
        }
        attached = Attached(bridge).also { it.load() }
    }

    /**
     * `insetsHandling: "passthrough"`: with three-button navigation, Android lays a translucent veil over the page behind the
     * buttons (from Android 10), and androidx' `enableEdgeToEdge()` (Tauri's template) sets a color like it on Android 8 and 9.
     * Before that the buttons are always white, and the color that keeps them visible stays.
     */
    @Suppress("DEPRECATION")
    private fun showPageBehindButtons(window: Window) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            window.navigationBarColor = Color.TRANSPARENT
        }
    }

    private fun call(invoke: Invoke, method: KeyboardPlugin.(PluginCall) -> Unit) {
        val call = PluginCall(invoke)
        // Before the WebView is there nobody can call; upstream's words for a plugin that is not there
        val keyboard = attached?.keyboard ?: return call.unimplemented()
        keyboard.method(call)
    }

    @Command
    fun show(invoke: Invoke) {
        call(invoke) { show(it) }
    }

    @Command
    fun hide(invoke: Invoke) {
        call(invoke) { hide(it) }
    }

    @Command
    fun setAccessoryBarVisible(invoke: Invoke) {
        call(invoke) { setAccessoryBarVisible(it) }
    }

    @Command
    fun setScroll(invoke: Invoke) {
        call(invoke) { setScroll(it) }
    }

    @Command
    fun setStyle(invoke: Invoke) {
        call(invoke) { setStyle(it) }
    }

    @Command
    fun setResizeMode(invoke: Invoke) {
        call(invoke) { setResizeMode(it) }
    }

    @Command
    fun getResizeMode(invoke: Invoke) {
        call(invoke) { getResizeMode(it) }
    }
}
