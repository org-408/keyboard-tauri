package com.org408.keyboard.tauri;

import android.util.Log;

/** The part of Capacitor's Logger that SystemBars uses */
public final class Logger {

    private Logger() {}

    public static void warn(String tag, String message) {
        Log.w("keyboard-tauri/" + tag, message);
    }
}
