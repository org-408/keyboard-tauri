package com.getcapacitor.plugin;

import android.content.pm.PackageInfo;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.webkit.WebViewCompat;
import com.org408.keyboard.tauri.Logger;
import com.org408.keyboard.tauri.Plugin;
import com.org408.keyboard.tauri.WebViewListener;
import com.org408.keyboard.tauri.CapacitorPlugin;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The insets half of Capacitor's SystemBars plugin (@capacitor/android 9.0.0), which {@code Keyboard.java} works with:
 * it sizes the page for the system bars and the keyboard, and {@code Keyboard.java} looks for this class by its name.
 * Left out: the style and the visibility of the bars (setStyle, show, hide, setAnimation), and their configuration.
 * The code is upstream's except for the lines marked "keyboard-tauri".
 */
@CapacitorPlugin
public class SystemBars extends Plugin {

    static final String INSETS_HANDLING_CSS = "css";
    static final String INSETS_HANDLING_DISABLE = "disable";
    static final String INSETS_HANDLING_NATIVE = "native";
    static final String INSETS_HANDLING_PASSTHROUGH = "passthrough"; // keyboard-tauri: not upstream's (docs/TECH-NOTES.md)

    // https://issues.chromium.org/issues/40699457
    private static final int WEBVIEW_VERSION_WITH_SAFE_AREA_FIX = 140;
    private static final Pattern WEBVIEW_MAJOR_VERSION_PATTERN = Pattern.compile("\\d+");

    static final String viewportMetaJSFunction = """
    function capacitorSystemBarsCheckMetaViewport() {
        const meta = document.querySelectorAll("meta[name=viewport]");
        if (meta.length == 0) {
            return false;
        }
        // get the last found meta viewport tag
        const metaContent = meta[meta.length - 1].content;
        return metaContent.includes("viewport-fit=cover");
    }
    capacitorSystemBarsCheckMetaViewport();
    """;

    private String insetsHandling = INSETS_HANDLING_NATIVE;
    private boolean hasViewportCover = false;

    // Declare variable at this scope to help prevent adding multiple listeners.
    private WebViewListener webViewListener;

    private void warnAboutUnsupportedConfigurationValues() {
        boolean keyboardResizeOnFullScreen = bridge.getConfig().getPluginConfiguration("Keyboard").getBoolean("resizeOnFullScreen", false);

        if (!INSETS_HANDLING_DISABLE.equals(insetsHandling) && keyboardResizeOnFullScreen) {
            Logger.warn(
                "SystemBars",
                "You should omit `plugins.keyboard-tauri.resizeOnFullScreen` in your `tauri.conf.json`. Other values can lead to unexpected behavior."
            );
        }
    }

    @Override
    public void load() {
        super.load();

        initSystemBars();
    }

    @Override
    protected void handleOnStart() {
        super.handleOnStart();

        if (INSETS_HANDLING_DISABLE.equals(insetsHandling)) {
            return;
        }

        if (webViewListener == null) {
            webViewListener = new WebViewListener() {
                @Override
                public void onPageCommitVisible(WebView view, String url) {
                    super.onPageCommitVisible(view, url);
                    bridge.getWebView().evaluateJavascript(viewportMetaJSFunction, (res) -> {
                        hasViewportCover = res.equals("true");

                        // Request new execution tree of `setOnApplyWindowInsetsListener`
                        bridge.getWebView().requestApplyInsets();
                    });
                }
            };
            this.getBridge().addWebViewListener(webViewListener);
        }
    }

    private void initSystemBars() {
        // If you already know what the value of the `viewport-fit=` meta tag is going to be,
        // passing it here through `initialViewportFitValueHint` can help prevent layout shifting.
        String configuredInitialViewportFitValueHint = getConfig().getString("initialViewportFitValueHint", "");
        hasViewportCover = "cover".equals(configuredInitialViewportFitValueHint);

        String configuredInsetsHandling = getConfig().getString("insetsHandling", INSETS_HANDLING_NATIVE);
        if (
            INSETS_HANDLING_CSS.equals(configuredInsetsHandling) ||
            INSETS_HANDLING_DISABLE.equals(configuredInsetsHandling) ||
            INSETS_HANDLING_PASSTHROUGH.equals(configuredInsetsHandling) || // keyboard-tauri
            INSETS_HANDLING_NATIVE.equals(configuredInsetsHandling)
        ) {
            insetsHandling = configuredInsetsHandling;
        } else {
            Logger.warn(
                "SystemBars",
                "Unknown insetsHandling value '" + configuredInsetsHandling + "'. Falling back to '" + INSETS_HANDLING_NATIVE + "'."
            );
            insetsHandling = INSETS_HANDLING_NATIVE;
        }

        warnAboutUnsupportedConfigurationValues();

        initWindowInsetsListener();
    }

    private void initWindowInsetsListener() {
        if (INSETS_HANDLING_DISABLE.equals(insetsHandling)) {
            return;
        }

        View view = getActivity().getWindow().getDecorView();

        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            boolean shouldPassthroughInsets =
                INSETS_HANDLING_PASSTHROUGH.equals(insetsHandling) || // keyboard-tauri: whatever the WebView's version
                getWebViewMajorVersion() >= WEBVIEW_VERSION_WITH_SAFE_AREA_FIX && hasViewportCover;

            Insets systemBarsInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime());
            // With `adjustNothing` the keyboard overlays the WebView, so it is handled as if it is not there
            boolean keyboardOverlaysWebView =
                (getActivity().getWindow().getAttributes().softInputMode & WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST) ==
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING ||
                bridge.isKeyboardOverlay(); // keyboard-tauri: `androidResize: "none"` before Android 11 (KeyboardOverlay.kt)
            boolean keyboardVisible = !keyboardOverlaysWebView && insets.isVisible(WindowInsetsCompat.Type.ime());

            if (shouldPassthroughInsets) {
                // We need to correct for a possible shown IME
                // keyboard-tauri: pageRoot, not the decor view itself, which also holds the bars' backgrounds (Bridge.java)
                bridge.pageRoot(v).setPadding(0, 0, 0, keyboardVisible ? imeInsets.bottom : 0);

                WindowInsetsCompat newInsets = withoutOverlayingKeyboard(
                    new WindowInsetsCompat.Builder(insets).setInsets(
                        WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout(),
                        Insets.of(
                            systemBarsInsets.left,
                            systemBarsInsets.top,
                            systemBarsInsets.right,
                            getBottomInset(systemBarsInsets, imeInsets, keyboardVisible)
                        )
                    ),
                    keyboardOverlaysWebView
                ).build();

                injectSafeAreaCSS(newInsets);

                return newInsets;
            }

            // We need to correct for a possible shown IME
            bridge.pageRoot(v).setPadding(
                systemBarsInsets.left,
                systemBarsInsets.top,
                systemBarsInsets.right,
                keyboardVisible ? imeInsets.bottom : systemBarsInsets.bottom
            );

            // Returning `WindowInsetsCompat.CONSUMED` breaks recalculation of safe area insets
            // So we have to explicitly set insets to `0`
            // See: https://issues.chromium.org/issues/461332423
            WindowInsetsCompat newInsets = withoutOverlayingKeyboard(
                new WindowInsetsCompat.Builder(insets).setInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout(),
                    Insets.of(0, 0, 0, 0)
                ),
                keyboardOverlaysWebView
            ).build();

            injectSafeAreaCSS(newInsets);

            return newInsets;
        });
    }

    private WindowInsetsCompat.Builder withoutOverlayingKeyboard(WindowInsetsCompat.Builder builder, boolean keyboardOverlaysWebView) {
        if (!keyboardOverlaysWebView) {
            return builder;
        }

        // WebView >= 139 shrinks its visual viewport for the IME insets it receives, which makes the page pannable above the keyboard.
        // Unlike Chrome it ignores `VirtualKeyboard.overlaysContent` and `interactive-widget=overlays-content`,
        // so not handing it the IME insets is the only way to opt out.
        // Setting them to `0` rather than consuming them keeps the WebView's inset state up to date.
        // See: https://developer.android.com/develop/ui/views/layout/webapps/understand-window-insets
        return builder.setInsets(WindowInsetsCompat.Type.ime(), Insets.NONE).setVisible(WindowInsetsCompat.Type.ime(), false);
    }

    private void injectSafeAreaCSS(WindowInsetsCompat insets) {
        // keyboard-tauri: the exact values; "css" below cuts them to whole pixels
        if (INSETS_HANDLING_PASSTHROUGH.equals(insetsHandling)) {
            bridge.setSafeAreaVariables(insets);
            return;
        }

        if (!INSETS_HANDLING_CSS.equals(insetsHandling)) {
            return;
        }

        Insets systemBarsInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());

        // Convert pixels to density-independent pixels
        float density = getActivity().getResources().getDisplayMetrics().density;
        float topPx = systemBarsInsets.top / density;
        float rightPx = systemBarsInsets.right / density;
        float bottomPx = systemBarsInsets.bottom / density;
        float leftPx = systemBarsInsets.left / density;

        // Execute JavaScript to inject the CSS
        getBridge().executeOnMainThread(() -> {
            if (bridge != null && bridge.getWebView() != null) {
                String script = String.format(
                    Locale.US,
                    """
                    try {
                      document.documentElement.style.setProperty("--safe-area-inset-top", "%dpx");
                      document.documentElement.style.setProperty("--safe-area-inset-right", "%dpx");
                      document.documentElement.style.setProperty("--safe-area-inset-bottom", "%dpx");
                      document.documentElement.style.setProperty("--safe-area-inset-left", "%dpx");
                    } catch(e) { console.error('Error injecting safe area CSS:', e); }
                    """,
                    (int) topPx,
                    (int) rightPx,
                    (int) bottomPx,
                    (int) leftPx
                );

                bridge.getWebView().evaluateJavascript(script, null);
            }
        });
    }

    private Integer getWebViewMajorVersion() {
        PackageInfo info = WebViewCompat.getCurrentWebViewPackage(getContext());
        return info != null ? parseWebViewMajorVersion(info.versionName) : 0;
    }

    static int parseWebViewMajorVersion(String versionName) {
        if (versionName == null) {
            return 0;
        }

        Matcher matcher = WEBVIEW_MAJOR_VERSION_PATTERN.matcher(versionName);
        if (!matcher.find()) {
            return 0;
        }

        try {
            return Integer.parseInt(matcher.group());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int getBottomInset(Insets systemBarsInsets, Insets imeInsets, boolean keyboardVisible) {
        // Only the part of the navigation bar the IME doesn't cover is left for the page to clear:
        // none for a docked IME, all of it for a floating one.
        // Deliberately not gated on the WebView version: measured on 148-156, Chromium corrects
        // this itself on API 35+ but not on API 29-34.
        if (keyboardVisible) {
            return Math.max(0, systemBarsInsets.bottom - imeInsets.bottom);
        }

        return systemBarsInsets.bottom;
    }
}
