package com.capacitorjs.plugins.keyboard;

import android.os.Handler;
import android.os.Looper;
import com.org408.keyboard.tauri.JSObject;
import com.org408.keyboard.tauri.Plugin;
import com.org408.keyboard.tauri.PluginCall;
import com.org408.keyboard.tauri.PluginMethod;
import com.org408.keyboard.tauri.CapacitorPlugin;

@CapacitorPlugin(name = "Keyboard")
public class KeyboardPlugin extends Plugin {

    private Keyboard implementation;

    @Override
    public void load() {
        execute(() -> {
            boolean resizeOnFullScreen = getConfig().getBoolean("resizeOnFullScreen", false);
            implementation = new Keyboard(getBridge(), resizeOnFullScreen);

            implementation.setKeyboardEventListener(this::onKeyboardEvent);
        });
    }

    @PluginMethod
    public void show(final PluginCall call) {
        execute(() ->
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                implementation.show();
                call.resolve();
            }, 350)
        );
    }

    @PluginMethod
    public void hide(final PluginCall call) {
        execute(() -> {
            if (!implementation.hide()) {
                call.reject("Can't close keyboard, not currently focused");
            } else {
                call.resolve();
            }
        });
    }

    @PluginMethod
    public void setAccessoryBarVisible(PluginCall call) {
        call.unimplemented();
    }

    @PluginMethod
    public void setStyle(PluginCall call) {
        call.unimplemented();
    }

    @PluginMethod
    public void setResizeMode(PluginCall call) {
        call.unimplemented();
    }

    @PluginMethod
    public void getResizeMode(PluginCall call) {
        call.unimplemented();
    }

    @PluginMethod
    public void setScroll(PluginCall call) {
        call.unimplemented();
    }

    void onKeyboardEvent(String event, int imeHeight) {
        int size = bridge.coveredHeight(imeHeight); // keyboard-tauri: what it covers of the page (Bridge.java)
        JSObject kbData = new JSObject();
        switch (event) {
            case Keyboard.EVENT_KB_WILL_SHOW:
            case Keyboard.EVENT_KB_DID_SHOW:
                String data = "{ 'keyboardHeight': " + size + " }";
                bridge.triggerWindowJSEvent(event, data);
                kbData.put("keyboardHeight", size);
                notifyListeners(event, kbData);
                break;
            case Keyboard.EVENT_KB_WILL_HIDE:
            case Keyboard.EVENT_KB_DID_HIDE:
                bridge.triggerWindowJSEvent(event);
                notifyListeners(event, kbData);
                break;
        }
    }

    @Override
    protected void handleOnDestroy() {
        implementation.setKeyboardEventListener(null);
    }
}
