package com.getcapacitor.plugin;

import static org.junit.Assert.assertEquals;

import androidx.core.graphics.Insets;
import java.lang.reflect.Method;
import org.junit.Test;

/** Upstream's SystemBarsTest (@capacitor/android 9.0.0) without the tests of the parts left out (show, hide) */
public class SystemBarsTest {

    @Test
    public void bottomInsetIsNavigationBarWhenKeyboardHidden() throws Exception {
        assertEquals(126, invokeGetBottomInset(126, 0, false));
    }

    @Test
    public void bottomInsetIsZeroWhenDockedKeyboardCoversNavigationBar() throws Exception {
        assertEquals(0, invokeGetBottomInset(126, 883, true));
    }

    @Test
    public void bottomInsetIsZeroWhenKeyboardInsetEqualsNavigationBar() throws Exception {
        assertEquals(0, invokeGetBottomInset(126, 126, true));
    }

    @Test
    public void bottomInsetIsUncoveredPartWhenKeyboardPartiallyCoversNavigationBar() throws Exception {
        assertEquals(76, invokeGetBottomInset(126, 50, true));
    }

    @Test
    public void bottomInsetIsNavigationBarWhenFloatingKeyboardCoversNothing() throws Exception {
        assertEquals(63, invokeGetBottomInset(63, 0, true));
    }

    @Test
    public void webViewMajorVersionIsParsedFromReleaseVersionName() {
        assertEquals(140, SystemBars.parseWebViewMajorVersion("140.0.7339.207"));
    }

    @Test
    public void webViewMajorVersionIsZeroForDeveloperBuild() {
        assertEquals(0, SystemBars.parseWebViewMajorVersion("Developer Build"));
    }

    @Test
    public void webViewMajorVersionIsZeroForEmptyVersionName() {
        assertEquals(0, SystemBars.parseWebViewMajorVersion(""));
    }

    @Test
    public void webViewMajorVersionIsZeroForDotOnlyVersionName() {
        assertEquals(0, SystemBars.parseWebViewMajorVersion("."));
    }

    @Test
    public void webViewMajorVersionIgnoresLeadingWhitespace() {
        assertEquals(140, SystemBars.parseWebViewMajorVersion(" 140.0.7339.207"));
    }

    @Test
    public void webViewMajorVersionIsZeroWhenNumberOverflows() {
        assertEquals(0, SystemBars.parseWebViewMajorVersion("99999999999.0"));
    }

    @Test
    public void webViewMajorVersionIsZeroForNullVersionName() {
        assertEquals(0, SystemBars.parseWebViewMajorVersion(null));
    }

    private int invokeGetBottomInset(int navigationBarBottom, int imeBottom, boolean keyboardVisible) throws Exception {
        Method getBottomInset = SystemBars.class.getDeclaredMethod("getBottomInset", Insets.class, Insets.class, boolean.class);
        getBottomInset.setAccessible(true);
        return (int) getBottomInset.invoke(
            new SystemBars(),
            Insets.of(0, 0, 0, navigationBarBottom),
            Insets.of(0, 0, 0, imeBottom),
            keyboardVisible
        );
    }
}
