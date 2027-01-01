package com.org408.keyboard.tauri

import app.tauri.plugin.Invoke
import org.json.JSONObject

// Upstream's Android plugin is written against Capacitor's PluginCall and JSObject. These are the parts of them it uses,
// on Tauri's Invoke, so the plugin's code stays upstream's (apart from the imports).
//
// A rejection resolves a marked result instead of rejecting (REJECTION_KEY), and the Rust side turns it back into
// { code, message }, the error upstream rejects with (src/error.rs says why).

/** Also in the Rust side (src/error.rs) */
const val REJECTION_KEY = "__keyboardTauriRejection"

open class PluginCall(private val respond: (JSObject?) -> Unit) {
    constructor(invoke: Invoke) : this({ result ->
        if (result == null) invoke.resolve() else invoke.resolve(app.tauri.plugin.JSObject(result.toString()))
    })

    fun resolve() = respond(null)

    fun reject(msg: String) = reject(msg, null)

    fun reject(msg: String, code: String?) {
        val rejection = JSObject()
        rejection.put("message", msg)
        if (code != null) rejection.put("code", code)
        respond(JSObject().apply { put(REJECTION_KEY, rejection) })
    }

    fun unimplemented() = reject("not implemented", "UNIMPLEMENTED")
}

/** Capacitor's JSObject, as far as upstream builds event data with it (its `put` does not throw) */
open class JSObject : JSONObject() {
    override fun put(key: String, value: Int): JSObject = apply { super.put(key, value) }
}
