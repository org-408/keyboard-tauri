package com.org408.keyboard.tauri

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BridgeTest {
    @Test
    fun configurationFallsBackToTheDefaults() {
        for (json in listOf("null", "{}", """{ "insetsHandling": 1, "resizeOnFullScreen": "yes" }""")) {
            val config = PluginConfig.parse(json)
            assertEquals("native", config.getString("insetsHandling", "native"))
            assertFalse(config.getBoolean("resizeOnFullScreen", false))
        }
        val config = PluginConfig.parse("""{ "insetsHandling": "css", "resizeOnFullScreen": true }""")
        assertEquals("css", config.getString("insetsHandling", "native"))
        assertTrue(config.getPluginConfiguration("Keyboard").getBoolean("resizeOnFullScreen", false))
    }

    @Test
    fun rejectionsAreMarkedForTheRustSide() {
        var answer: JSONObject? = null
        PluginCall { answer = it }.unimplemented()
        val rejection = answer!!.getJSONObject("__keyboardTauriRejection")
        assertEquals("not implemented", rejection.getString("message"))
        assertEquals("UNIMPLEMENTED", rejection.getString("code"))

        PluginCall { answer = it }.reject("Can't close keyboard, not currently focused")
        assertFalse(answer!!.getJSONObject("__keyboardTauriRejection").has("code"))
    }
}
