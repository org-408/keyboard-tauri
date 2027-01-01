package com.org408.keyboard.tauri;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebView;
import androidx.appcompat.app.AppCompatActivity;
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
