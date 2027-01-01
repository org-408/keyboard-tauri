import Foundation
import UIKit
import WebKit

/// The part of Capacitor's `PluginConfig` that upstream's plugin uses, on `plugins["keyboard-tauri"]` of `tauri.conf.json`
struct PluginConfig {
    let values: [String: Any]

    func getString(_ key: String) -> String? {
        return values[key] as? String
    }

    func getString(_ key: String, _ defaultValue: String) -> String {
        return getString(key) ?? defaultValue
    }
}

/// The part of Capacitor's bridge (`CapacitorBridge.swift`) that upstream's plugin uses
final class Bridge {
    /// Capacitor's instance configuration, as far as upstream reads it
    struct Config {
        /// Capacitor's `ios.scrollEnabled`, `true` by default. Tauri has no such setting.
        let scrollingEnabled = true
        /// Capacitor's `backgroundColor`: `backgroundColor` of the (first) window in `tauri.conf.json`, sent by the Rust
        /// side (`src/mobile.rs`)
        var backgroundColor: UIColor?
    }

    var config = Config()
    weak var webView: WKWebView?

    func evalWithJs(_ js: String) {
        DispatchQueue.main.async {
            self.webView?.evaluateJavaScript(js, completionHandler: nil)
        }
    }

    func triggerWindowJSEvent(eventName: String, data: String = "{}") {
        evalWithJs(Bridge.windowEventScript(eventName, data))
    }

    /// What Capacitor's `window.Capacitor.triggerEvent(name, 'window', data)` does (`createEvent` in `core/native-bridge.ts`)
    static func windowEventScript(_ eventName: String, _ data: String) -> String {
        return "(function () { var data = \(data); var ev = document.createEvent('Events'); "
            + "ev.initEvent('\(eventName)', false, false); "
            + "for (var i in data) { if (data.hasOwnProperty(i)) { ev[i] = data[i]; } } window.dispatchEvent(ev); })()"
    }
}
