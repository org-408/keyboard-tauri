package com.org408.keyboard.tauri;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Capacitor's PluginConfig on `plugins["keyboard-tauri"]` of tauri.conf.json. Upstream reads two sections, `Keyboard` and
 * `SystemBars`; here both are the one section, their names do not overlap.
 */
public class PluginConfig {

    private final JSONObject config;

    public PluginConfig(JSONObject config) {
        this.config = config;
    }

    /** The configuration Tauri hands to a plugin: JSON text, `null` when the app has none */
    public static PluginConfig parse(String json) {
        try {
            return new PluginConfig(new JSONObject(json));
        } catch (JSONException e) {
            return new PluginConfig(new JSONObject());
        }
    }

    /** Capacitor's CapConfig.getPluginConfiguration */
    public PluginConfig getPluginConfiguration(String pluginId) {
        return this;
    }

    public String getString(String configKey, String defaultValue) {
        Object value = config.opt(configKey);
        return value instanceof String ? (String) value : defaultValue;
    }

    public boolean getBoolean(String configKey, boolean defaultValue) {
        Object value = config.opt(configKey);
        return value instanceof Boolean ? (Boolean) value : defaultValue;
    }
}
