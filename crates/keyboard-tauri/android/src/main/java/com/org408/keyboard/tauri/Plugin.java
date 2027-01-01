package com.org408.keyboard.tauri;

import android.content.Context;
import androidx.appcompat.app.AppCompatActivity;

/** The part of Capacitor's Plugin that upstream's KeyboardPlugin and SystemBars use, on {@link Bridge} */
public class Plugin {

    protected Bridge bridge;

    public void setBridge(Bridge bridge) {
        this.bridge = bridge;
    }

    public Bridge getBridge() {
        return bridge;
    }

    public void load() {}

    protected void handleOnStart() {}

    protected void handleOnDestroy() {}

    public PluginConfig getConfig() {
        return bridge.getConfig();
    }

    public AppCompatActivity getActivity() {
        return bridge.getActivity();
    }

    public Context getContext() {
        return bridge.getContext();
    }

    public void execute(Runnable runnable) {
        bridge.execute(runnable);
    }

    protected void notifyListeners(String eventName, JSObject data) {
        bridge.notifyListeners(eventName, data);
    }

    /** {@link Bridge} drives the plugin from Tauri's hooks (Capacitor's bridge is in the plugin's package) */
    final void start() {
        handleOnStart();
    }

    final void destroy() {
        handleOnDestroy();
    }
}
