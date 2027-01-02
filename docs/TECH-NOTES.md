# Technical notes

Decisions of the port and what differs from the Capacitor plugin. What was read in which source, what the unit tests cover,
and what was seen on an emulator or a simulator, is said at each point.

## The rule

An app does three things: registers the plugin (with its permission), configures it in `tauri.conf.json`, and imports it.
Everything that is specific to Tauri, to an OS version or to a WebView version stays in the plugin.
`__tests__/appSurface.test.ts` keeps the tester app to that.

## Bridge

- **Commands, listeners, rejections, channels**: as in the sibling plugins (admob-tauri, purchases-tauri, firebase-tauri).
  Rust passes the arguments through; `notifyListeners` is Tauri's `trigger`; a rejection travels as a marked result
  (`__keyboardTauriRejection`) because Tauri's bridges do not keep one whole (`src/error.rs`).
- **Window events**: upstream's `triggerWindowJSEvent` calls `window.Capacitor.triggerEvent`. There is no such object here, so
  the script does what that function does (`createEvent` in Capacitor's `core/native-bridge.ts`).
- **Android**: upstream's `Keyboard.java`, `KeyboardPlugin.java` and `SystemBars.java` keep their package names. What they use
  of Capacitor is in `com.org408.keyboard.tauri` (`Bridge`, `Plugin`, `PluginConfig`, `PluginCall`, ...), so only the imports
  differ, plus the lines marked `keyboard-tauri`. `apiParity` compares them with the npm packages line by line.
- **iOS**: `Keyboard.m` is rewritten in Swift with its function names, order and marks. `apiParity` checks names and order.
- **Configuration**: upstream reads two sections, `Keyboard` and `SystemBars`. They are one here; the names do not overlap
  once the bars' `style` and `hidden` are left out.

## Changes to upstream's native code

| Where | Change | Why |
| --- | --- | --- |
| `SystemBars.java` | Without the style and visibility of the bars, which also set the decor view's background color | Not this plugin's subject |
| `SystemBars.java` | `\|\| bridge.isKeyboardOverlay()` where it asks for `adjustNothing` | Android 10 and earlier, below |
| `SystemBars.java` | The padding goes on `android.R.id.content`, `bridge.pageRoot` | The decor view also lays out the backgrounds of the system bars. Padded, it pushes them over the page: seen on an emulator (Android 16, WebView 134, three-button navigation, `enableEdgeToEdge()` as in Tauri's template) as a white veil over the last 48dp. Not the views between the two: they fit the system windows themselves and set their padding back to 0 (tried, same emulator) |
| `KeyboardPlugin.java` | With `androidResize: "none"`, `keyboardHeight` is `bridge.coveredHeight`: less what the page already leaves free at the bottom | Android counts from the bottom of the window. A page padded for an old WebView ends above the navigation bar, and moving the input up by the whole height left a 48dp gap |
| `SystemBars.java` | `insetsHandling: "passthrough"`: one more value, one more condition on `shouldPassthroughInsets`, and the variables set by `bridge.setSafeAreaVariables` | Below |
| `SystemBars.java` | The warning about `resizeOnFullScreen` names `tauri.conf.json` | |
| `Keyboard.java` | The listener on `android.R.id.content` is not set when `SystemBars` is there | Conflicts, below |
| `Keyboard.m` | `autoBackdropColor: "auto"` uses `backgroundColor` of the first window of `tauri.conf.json` | It is what Capacitor's `backgroundColor` is in Tauri. The Rust side sends it at startup |
| `Keyboard.m` | `ios.scrollEnabled` counts as `true` | Capacitor's default; Tauri has no such setting |
| `Keyboard.m` | The plugin stays with the first web view | Tauri calls `load` again for each further one |
| both | `execute` runs on the main thread, not on a plugin thread (Android) | The insets listener is there before the window's first insets |

## Android: `onPageCommitVisible`

`SystemBars` looks for `viewport-fit=cover` in the page when a new document becomes visible
(`WebViewClient.onPageCommitVisible`). Neither Tauri nor wry passes that on, and a plugin cannot replace wry's client.

Chromium makes that callback itself from two things (`AwWebContentsObserver.didFinishNavigationInPrimaryMainFrame`): when a
navigation commits, it posts a visual state callback, and when that one completes it calls `onPageCommitVisible`. Both are
available here. The commit arrives as `doUpdateVisitedHistory`, which Tauri gives to plugins as `onWebViewHistoryChanged`
(**from Tauri 2.13, hence the minimum version**), and `WebView.postVisualStateCallback` is public.

- A reload and a navigation to another page pass through it, so the page is read again and the CSS variables are set again.
- It also runs for `pushState` and fragments, where upstream's does not. The page's viewport tag is then read once more.
- Not used: Tauri's `on_page_load`. Its `Started` can come before the commit when the page itself navigates
  (`pageStartedOnCommitEnabled` in the same file), so the old document would be read, and `Finished` waits for every resource.

## Android: an activity created again

Rotation does not create the activity again (Tauri's manifest lists it in `configChanges`), but for example a change of the
display size does, and so does coming back to an app whose activity was closed. Tauri then makes a new WebView in the new
activity, but does not call the plugin's `load` a second time. The plugin notices it in the same hook: a WebView it does not
know, when its own activity is destroyed, is the new one, and everything is set up on it again (soft input mode, both
listeners). A second window does not take the plugin over: it stays with the first. Unit tests:
`KeyboardTauriPluginTest`.

Not handled: listeners the page registered before a reload stay in Tauri's `Plugin` class, which has no way to clear
them from outside. Sending to them has no effect on the new page. This is the same for every Tauri plugin.

## Android: `insetsHandling: "passthrough"`

Upstream has two ways for a page with `viewport-fit=cover` and chooses by the WebView's version. From 140 on
(`shouldPassthroughInsets`) the page lies under the bars and the insets are passed on to the WebView. Before 140, whose
`env(safe-area-inset-*)` cannot be relied on, the page is padded and told that there are no bars. What is behind the bars is then
the window's background, not the page: seen in an app as two pale strips above and below a purple page (Android 15, WebView 124).
`css` does not change that, it only repeats the insets that are left, which are 0 there.

`passthrough` is upstream's first way on every version, named after its variable. What `env()` gives on an old WebView does not
matter, because the measured values go into the variables `css` uses, and the page reads those first.

- It does not look at `viewport-fit=cover`: the setting already says that the page handles the bars.
- The values are not cut to whole pixels. At a density of 2.625 a status bar of 128px is 48.76 CSS pixels; with upstream's 48 the
  page would be up to one pixel under it.
- The keyboard is treated as in upstream's first way: without `androidResize: "none"` the page shrinks for it, and the bottom
  variable is 0 while it is there.
- With three-button navigation Android lays a translucent veil behind the buttons, so that they stay visible on any page
  (`Window.setNavigationBarContrastEnforced`, from Android 10); `enableEdgeToEdge()` of Tauri's template leaves it on, and sets a
  color like it on Android 8 and 9. `passthrough` turns it off, in `KeyboardTauriPlugin.kt`: what is behind the bars is the page's
  to decide. A Capacitor app that sets its insets listener in `onCreate` does not show the veil either, because the decor view
  then never lays it out; here the WebView comes after the window's first insets. On Android 7 the buttons are always white, and
  the color stays.
- The default is upstream's (`native`).

## Android: `androidResize`

Upstream's `resize` is iOS-only, and a Capacitor app that wants the keyboard over the page writes `adjustNothing` in its
manifest. `androidResize: "none"` is the bridge for that: the plugin sets it with `Window.setSoftInputMode` (only the
adjust part of the mode; the state part stays). Left out or `native`, nothing is set, as upstream does. An unknown value
is logged and treated as `native`, as `SystemBars` treats `insetsHandling`.

With `adjustNothing`, `SystemBars` also keeps the keyboard's insets from the WebView (`withoutOverlayingKeyboard`): a WebView
from version 139 would shrink its visual viewport for them. This does not work with `insetsHandling: "disable"`.

### Android 10 and earlier

**With `adjustNothing` the keyboard's height cannot be read there, and no event comes.**

- Before API 30 there is no inset type for the keyboard. androidx works it out (`WindowInsetsCompat.Impl20.getInsetsForType`,
  `Type.IME`) from the system window insets (its comment: "the adjustResize case on < API 30") or else from the root view's
  visible insets ("the adjustPan case").
- With `adjustNothing` the window manager puts the keyboard in neither. `DisplayPolicy.layoutWindowLw` in
  `android10-release`: `if (adjust != SOFT_INPUT_ADJUST_NOTHING) vf.set(displayFrames.mCurrent) else vf.set(cf)`, the visible
  frame is the content frame, and the content frame only leaves room for the keyboard with `adjustResize`.

So with `androidResize: "none"` the plugin sets `adjustResize` there, which makes the insets arrive, and `SystemBars`, which
stands between the window and the page, treats them as it does with `adjustNothing`: no padding, and nothing about the keyboard
for the WebView. `Keyboard.java` reads the root insets, so the events have the height. The page gets the same as on newer
versions. `InsetsTest` checks the insets part on API 29 (Robolectric); **not checked on a device**. With
`insetsHandling: "disable"` nothing stands in between, so plain `adjustNothing` is set, without events.

An app that sets `adjustNothing` in its own manifest gets upstream's behaviour: no events on Android 10 and earlier.

## Android: one insets listener per view

`setOnApplyWindowInsetsListener` replaces the listener that was there, and a view does not tell whether it has one.

| View | Upstream | Here |
| --- | --- | --- |
| `android.R.id.content` | `Keyboard.java` | **No listener**, only the padding. Upstream's listener there only serves `resizeOnFullScreen`, and returns without doing anything when `SystemBars` is there, which is always |
| decor view | `SystemBars.java` | The same. Whoever sets one later replaces it. Before Android 11 androidx also keeps its animation callbacks (the keyboard events) in that listener |

The second one cannot be avoided. `insetsHandling: "disable"` leaves both views alone. From Android 11 the events do not
depend on any listener.

Another plugin or the app must not set the padding of `android.R.id.content` for the same bars: it sees the insets after
`SystemBars`, already zero, and would set the padding back to 0. (`OldWebViewInsets` of `@org-408/app-platform` is such a
listener. Its job is done here, and it has to step aside in an app that uses this plugin.)

## Versions

- Android: `minSdk` 24 is Tauri's default; upstream's 26 is Capacitor 9's minimum and nothing in the ported code needs it.
  `androidx.core` 1.15.0, `appcompat` 1.7.1 and `webkit` 1.12.1 instead of Capacitor's 1.19.1, 1.8.0 and 1.17.1, as in
  admob-tauri; they have every function the code calls. An app that brings newer ones uses those.
- iOS: 15.0 is the default of Tauri 2.13 and the lowest Xcode 27 builds for.
- An app needs `serde_json` in `src-tauri/Cargo.toml` as soon as `tauri.conf.json` configures any plugin: `generate_context!`
  refers to it. Tauri's app template has it.

## Checked

With the tester app, 2027-01-01, opening and closing the keyboard by tapping the input:

- Android emulator (Android 16, WebView 134, three-button navigation): without `androidResize` the page shrinks
  (`innerHeight` 842 to 554) and the input sits on the keyboard. With `"none"` the page keeps its size, `visualViewport.offsetTop`
  stays 0, and moving the input up by `keyboardHeight` (288) puts it at the same place. Each event comes once.
- iOS 27.2 simulator (iPhone): `native` shrinks the page (874 to 538). `none` leaves it, and iOS does not push it up. No
  accessory bar. Each event comes once, with 336.

## Not checked

- A real device; WebView 140 or later (only `InsetsTest`); gesture navigation; Android 10 and earlier; an activity created
  again; iPad (the QuickType bar, Stage Manager); the keyboard style, the accessory bar turned on, `setScroll`, the `body`
  and `ionic` modes, the backdrop color.
- The Swift unit tests (`ios/Tests`) have not been compiled or run. The plugin itself is compiled in the tester app.
