package com.org408.keyboard.tauri

import android.view.WindowManager.LayoutParams
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@Suppress("DEPRECATION")
@RunWith(RobolectricTestRunner::class)
class KeyboardOverlayTest {
    private fun plan(json: String, sdk: Int) = KeyboardOverlay.plan(PluginConfig.parse(json), sdk)

    private val unchanged = KeyboardOverlay.Plan(null, false)

    @Test
    fun theWindowIsLeftAloneWithoutTheSetting() {
        for (sdk in listOf(24, 29, 30, 36)) {
            assertEquals(unchanged, plan("null", sdk))
            assertEquals(unchanged, plan("""{ "resize": "none" }""", sdk))
            assertEquals(unchanged, plan("""{ "androidResize": "native" }""", sdk))
            assertEquals(unchanged, plan("""{ "androidResize": "nonsense" }""", sdk))
        }
    }

    @Test
    fun noneIsAdjustNothingFromAndroid11() {
        assertEquals(
            KeyboardOverlay.Plan(LayoutParams.SOFT_INPUT_ADJUST_NOTHING, false),
            plan("""{ "androidResize": "none" }""", 30),
        )
    }

    @Test
    fun noneIsEmulatedBeforeAndroid11() {
        assertEquals(
            KeyboardOverlay.Plan(LayoutParams.SOFT_INPUT_ADJUST_RESIZE, true),
            plan("""{ "androidResize": "none" }""", 29),
        )
        // nobody to emulate it
        assertEquals(
            KeyboardOverlay.Plan(LayoutParams.SOFT_INPUT_ADJUST_NOTHING, false),
            plan("""{ "androidResize": "none", "insetsHandling": "disable" }""", 29),
        )
    }

    @Test
    fun onlyTheAdjustPartOfTheModeChanges() {
        val state = LayoutParams.SOFT_INPUT_STATE_HIDDEN
        assertEquals(
            state or LayoutParams.SOFT_INPUT_ADJUST_NOTHING,
            KeyboardOverlay.softInputMode(state or LayoutParams.SOFT_INPUT_ADJUST_PAN, LayoutParams.SOFT_INPUT_ADJUST_NOTHING),
        )
    }
}
