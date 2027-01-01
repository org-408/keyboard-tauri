package com.org408.keyboard.tauri

import android.os.Build
import android.view.WindowManager.LayoutParams

/**
 * `androidResize` of the configuration, which upstream does not have: in a Capacitor app the same is done with
 * `android:windowSoftInputMode="adjustNothing"` in the manifest. `"none"` lets the keyboard lie over the page; without it
 * (or with `"native"`) the window's soft input mode is left alone, as upstream does.
 *
 * From Android 11 that is `adjustNothing`: the keyboard's insets still reach the window, so the events come with its
 * height. Before Android 11 they do not: with `adjustNothing` the window manager keeps the keyboard out of both the
 * content and the visible insets, the only two places androidx reads it from, and there would be no event and no height.
 * There the window is `adjustResize`, so the insets arrive, and SystemBars, which stands between the window and the
 * page, treats the keyboard as it does with `adjustNothing` ([Plan.emulated]).
 */
internal object KeyboardOverlay {
    /** [adjust]: what to set as the window's `SOFT_INPUT_ADJUST_*`, or null to leave it alone */
    data class Plan(val adjust: Int?, val emulated: Boolean)

    fun plan(config: PluginConfig, sdk: Int): Plan {
        when (val value = config.getString("androidResize", "native")) {
            "none" -> Unit
            "native" -> return Plan(null, false)
            else -> {
                Logger.warn("Keyboard", "Unknown androidResize value '$value'. Falling back to 'native'.")
                return Plan(null, false)
            }
        }
        // With insetsHandling "disable" SystemBars does not handle the insets, so it cannot stand in for adjustNothing
        if (sdk >= Build.VERSION_CODES.R || config.getString("insetsHandling", "native") == "disable") {
            return Plan(LayoutParams.SOFT_INPUT_ADJUST_NOTHING, false)
        }
        @Suppress("DEPRECATION")
        return Plan(LayoutParams.SOFT_INPUT_ADJUST_RESIZE, true)
    }

    /** The window's soft input mode with its adjust part replaced (the state part stays) */
    fun softInputMode(current: Int, adjust: Int): Int = (current and LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or adjust
}
