package com.org408.keyboard.tauri;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.WebView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.WindowInsetsCompat;
import java.util.ArrayList;
import java.util.List;

/**
 * The part of Capacitor's Bridge that upstream's Keyboard, KeyboardPlugin and SystemBars use, for one activity and its
 * WebView. An activity that Android creates again gets a new one (KeyboardTauriPlugin.kt).
 */
public class Bridge {

    /** Where Capacitor's notifyListeners goes: Tauri's trigger */
    public interface Listeners {
        void notify(String eventName, JSObject data);
    }

    private final AppCompatActivity activity;
    private final WebView webView;
    private final PluginConfig config;
    private final boolean keyboardOverlay;
    private final Listeners listeners;
    private final List<WebViewListener> webViewListeners = new ArrayList<>();

    public Bridge(AppCompatActivity activity, WebView webView, PluginConfig config, boolean keyboardOverlay, Listeners listeners) {
        this.activity = activity;
        this.webView = webView;
        this.config = config;
        this.keyboardOverlay = keyboardOverlay;
        this.listeners = listeners;
    }

    public AppCompatActivity getActivity() {
        return activity;
    }

    public Context getContext() {
        return activity;
    }

    public WebView getWebView() {
        return webView;
    }

    public PluginConfig getConfig() {
        return config;
    }

    /** Not Capacitor's: the keyboard lies over the page although the window is not `adjustNothing` (KeyboardOverlay.kt) */
    public boolean isKeyboardOverlay() {
        return keyboardOverlay;
    }

    /**
     * Not Capacitor's: the view that makes the room for the bars and the keyboard. Upstream pads the decor view, but that one
     * also lays out the window's own backgrounds of the system bars, and its padding pushes them over the page: with
     * `enableEdgeToEdge()` (Tauri's template) and three-button navigation, a white veil over the last 48dp. The content view
     * holds the page and what other plugins put over it (a banner), and no bar. The views between the two fit the system
     * windows themselves, which sets their padding back.
     */
    public View pageRoot(View decorView) {
        View content = decorView.findViewById(android.R.id.content);
        return content != null ? content : decorView;
    }

    /**
     * Not Capacitor's: how much of the page the keyboard covers, in dp. Android counts the keyboard from the bottom of the
     * window. Where the page lies under the keyboard (`androidResize: "none"`) but ends above the navigation bar, because an
     * older WebView is padded for it, that is more than it covers. Elsewhere the height stays as upstream gives it.
     */
    public int coveredHeight(int imeHeight) {
        if (!"none".equals(config.getString("androidResize", "native"))) return imeHeight;
        float density = activity.getResources().getDisplayMetrics().density;
        return Math.max(0, imeHeight - Math.round(pageRoot(activity.getWindow().getDecorView()).getPaddingBottom() / density));
    }

    /**
     * Not Capacitor's: the `--safe-area-inset-*` variables of `insetsHandling: "passthrough"`, in CSS pixels. Not cut to whole
     * pixels as "css" does: on a density of 2.625 the page would end up to one pixel under the bar.
     */
    public void setSafeAreaVariables(WindowInsetsCompat insets) {
        Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
        eval(safeAreaScript(bars, activity.getResources().getDisplayMetrics().density));
    }

    static String safeAreaScript(Insets bars, float density) {
        return (
            "(function (root) { if (!root) return; " + // the first insets can come before there is a document
            safeAreaVariable("top", bars.top / density) +
            safeAreaVariable("right", bars.right / density) +
            safeAreaVariable("bottom", bars.bottom / density) +
            safeAreaVariable("left", bars.left / density) +
            "})(document.documentElement)"
        );
    }

    private static String safeAreaVariable(String side, float value) {
        return "root.style.setProperty('--safe-area-inset-" + side + "', '" + value + "px'); ";
    }

    public void addWebViewListener(WebViewListener webViewListener) {
        webViewListeners.add(webViewListener);
    }

    void onPageCommitVisible(String url) {
        for (WebViewListener listener : webViewListeners) {
            listener.onPageCommitVisible(webView, url);
        }
    }

    void notifyListeners(String eventName, JSObject data) {
        listeners.notify(eventName, data);
    }

    public void eval(final String js) {
        executeOnMainThread(() -> webView.evaluateJavascript(js, null));
    }

    public void triggerWindowJSEvent(final String eventName) {
        triggerWindowJSEvent(eventName, "{}");
    }

    public void triggerWindowJSEvent(final String eventName, final String data) {
        eval(windowEventScript(eventName, data));
    }

    /** What Capacitor's `window.Capacitor.triggerEvent(name, 'window', data)` does (createEvent in core/native-bridge.ts) */
    static String windowEventScript(String eventName, String data) {
        return (
            "(function () { var data = " +
            data +
            "; var ev = document.createEvent('Events'); ev.initEvent('" +
            eventName +
            "', false, false); for (var i in data) { if (data.hasOwnProperty(i)) { ev[i] = data[i]; } } window.dispatchEvent(ev); })()"
        );
    }

    /**
     * Capacitor runs it on the plugins' thread. Here it is the main thread, where the views belong, and at once when
     * called from there, so that the listeners are in place before the window's first insets.
     */
    public void execute(Runnable runnable) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runnable.run();
        } else {
            executeOnMainThread(runnable);
        }
    }

    public void executeOnMainThread(Runnable runnable) {
        new Handler(Looper.getMainLooper()).post(runnable);
    }
}
