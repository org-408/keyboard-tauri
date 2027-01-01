package com.org408.keyboard.tauri;

import android.webkit.WebView;

/** The part of Capacitor's WebViewListener that SystemBars uses */
public abstract class WebViewListener {

    /** A new document is on screen (WebViewClient.onPageCommitVisible; see KeyboardTauriPlugin.kt for where it comes from) */
    public void onPageCommitVisible(WebView view, String url) {}
}
