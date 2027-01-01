import Foundation
import Tauri

/// Upstream's plugin is written against Capacitor's `CAPPluginCall`. This is the part of that surface it uses, on Tauri's
/// `Invoke`.
///
/// The arguments are the object the page sent (what `CAPPluginCall.options` holds). A rejection resolves a marked
/// result instead of rejecting (`PluginCall.rejectionKey`), and the Rust side turns it back into `{ code, message }`,
/// the error upstream rejects with (`src/error.rs` says why).
final class PluginCall {
    /// Also in the Rust side (`src/error.rs`)
    static let rejectionKey = "__keyboardTauriRejection"

    let invoke: Invoke
    let options: [String: Any]

    init(_ invoke: Invoke) {
        self.invoke = invoke
        self.options = PluginCall.parse(invoke.getRawArgs())
    }

    static func parse(_ rawArgs: String) -> [String: Any] {
        let data = Data(rawArgs.utf8)
        return ((try? JSONSerialization.jsonObject(with: data)) as? [String: Any]) ?? [:]
    }

    func getString(_ key: String, _ defaultValue: String) -> String {
        return options[key] as? String ?? defaultValue
    }

    func getBool(_ key: String, _ defaultValue: Bool) -> Bool {
        return options[key] as? Bool ?? defaultValue
    }

    func resolve() {
        invoke.resolve()
    }

    func resolve(_ data: [String: Any]) {
        invoke.resolve(data.mapValues { Optional($0) })
    }

    func unimplemented() {
        invoke.resolve(PluginCall.rejection("not implemented", "UNIMPLEMENTED").mapValues { Optional($0) })
    }

    /// The marked result a rejection travels as
    static func rejection(_ message: String, _ code: String) -> [String: Any] {
        return [rejectionKey: ["message": message, "code": code]]
    }
}
