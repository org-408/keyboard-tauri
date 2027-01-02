# keyboard-tauri

A [Tauri 2](https://tauri.app) plugin for the on-screen keyboard on iOS and Android: a port of
[`@capacitor/keyboard`](https://github.com/ionic-team/capacitor-keyboard) 9.0.0 that keeps its API (same method names,
arguments, results and events), so an app moving from Capacitor to Tauri Mobile only changes an import.

It reports when the keyboard shows and hides and how high it is, hides or shows it, and decides what happens to the page:
resized to fit above the keyboard, or left alone. On Android it includes the insets half of Capacitor's `SystemBars`, which
upstream relies on to keep the page clear of the keyboard and the system bars.

Status: **v0.1.1, early.** The code builds for both platforms and its unit tests pass. Opening and closing the keyboard was
checked on an Android 16 emulator and an iOS 27 simulator. **It has not been checked on a real device yet**
([what was and was not checked](https://github.com/org-408/keyboard-tauri/blob/develop/docs/TECH-NOTES.md#checked)).

This is an independent community project. It is not affiliated with or endorsed by Ionic, the Capacitor team or the Tauri
Programme. It is not an official Tauri plugin.

## Install

Three steps, and nothing else: no change to `MainActivity`, `AndroidManifest.xml` or the Xcode project, no check for the
system or the WebView version, no call at startup.

**1. Register the plugin and allow its commands**

```sh
cargo add keyboard-tauri       # in src-tauri
npm install keyboard-tauri     # TypeScript API
```

```rust
// src-tauri/src/lib.rs
tauri::Builder::default().plugin(keyboard_tauri::init())
```

```json
// src-tauri/capabilities/default.json
{ "permissions": ["core:default", "keyboard-tauri:default"] }
```

**2. Configure it in `tauri.conf.json`**, where `capacitor.config` had `Keyboard` and `SystemBars` (optional)

```json
{
  "plugins": {
    "keyboard-tauri": { "resize": "native", "insetsHandling": "css", "initialViewportFitValueHint": "cover" }
  }
}
```

**3. Change the import**

```diff
-import { Keyboard, KeyboardResize, KeyboardStyle } from '@capacitor/keyboard';
+import { Keyboard, KeyboardResize, KeyboardStyle } from 'keyboard-tauri';
```

Requirements: Tauri 2.13 or later, iOS 15.0, Android 7.0 (`minSdk` 24). These are Tauri's own defaults; upstream needs iOS
16 and Android 8 because Capacitor 9 does.

## Configuration

`plugins["keyboard-tauri"]` in `tauri.conf.json`. Names, values and defaults are upstream's, except for `androidResize`
and the value `passthrough`.

| Setting | Platform | Values (default first) | |
| --- | --- | --- | --- |
| `resize` | iOS | `native`, `body`, `ionic`, `none` | What is resized when the keyboard shows: the web view, `<body>`, `<ion-app>`, or nothing |
| `style` | iOS | the device's, `DARK`, `LIGHT` | The keyboard's appearance |
| `autoBackdropColor` | iOS | `off`, `auto`, `dom` | The color behind the keyboard. `auto`: `backgroundColor` of the first window in `tauri.conf.json`, otherwise the page's; `dom`: the page's `<body>` |
| `resizeOnFullScreen` | Android | `false`, `true` | No effect, as in a Capacitor 9 app: `insetsHandling` does this work. Accepted so that a configuration can be moved as it is |
| `insetsHandling` | Android | `native`, `css`, `disable`, `passthrough` | `SystemBars.insetsHandling`. Keeps the page clear of the system bars and the keyboard; `css` also sets `--safe-area-inset-top` / `-right` / `-bottom` / `-left`; `disable` leaves the insets alone; `passthrough` (**not in Capacitor**) leaves the bars to the page ([below](#the-page-under-the-system-bars-insetshandling-passthrough)) |
| `initialViewportFitValueHint` | Android | none, `cover` | `SystemBars.initialViewportFitValueHint`. Set it to `cover` if the page has `viewport-fit=cover`, to avoid a layout shift at startup |
| `androidResize` | Android | `native`, `none` | **Not in Capacitor.** `none`: the keyboard lies over the page, which keeps its size |

### The page under the system bars (`insetsHandling: "passthrough"`)

With `native` and `css`, as in Capacitor, a page with `viewport-fit=cover` only reaches under the system bars on WebView 140 or
later. On an older one the page is made smaller, and the window's background shows behind the bars. With `passthrough` the page
reaches under the bars on every version, so its own colors go on behind them, and it keeps clear of them itself:

```json
{ "insetsHandling": "passthrough" }
```

```css
:root {
  --safe-top: var(--safe-area-inset-top, env(safe-area-inset-top, 0px));
  --safe-bottom: var(--safe-area-inset-bottom, env(safe-area-inset-bottom, 0px));
}
```

The plugin sets `--safe-area-inset-top` / `-right` / `-bottom` / `-left` on Android, with the exact values (`css` cuts them to
whole pixels). On iOS, on a desktop and in a browser they are not set, and `env()` is used. The variables arrive when the page
becomes visible; until then `env()` is used on an old WebView too, whose values are not reliable. With three-button navigation the
plugin also turns off the translucent veil Android lays over the page behind the buttons (Android 8 and later); their color
follows the light or dark theme, so the page's color there has to suit them. A page that does not keep clear of the bars lies under them,
with or without `viewport-fit=cover`.

### The keyboard over the page (`androidResize: "none"`)

Upstream's `resize` is for iOS only. On Android a Capacitor app gets the same with
`android:windowSoftInputMode="adjustNothing"` in its manifest. Here it is a setting, and the plugin applies it to the window.
Without it the window's mode is left as the app has it. For both platforms:

```json
{ "resize": "none", "androidResize": "none" }
```

The events still come with the keyboard's height, so the page can move what has to stay visible:

```ts
Keyboard.addListener('keyboardWillShow', ({ keyboardHeight }) => {
  form.style.marginBottom = `${keyboardHeight}px`;
});
Keyboard.addListener('keyboardWillHide', () => {
  form.style.marginBottom = '';
});
```

On Android 10 and earlier, `adjustNothing` hides the keyboard's height from the app completely (no event comes), so there the
plugin reaches the same result in another way
([details](https://github.com/org-408/keyboard-tauri/blob/develop/docs/TECH-NOTES.md#android-10-and-earlier)). That needs
`insetsHandling` to be anything but `disable`.

## Usage

The API is upstream's: see its [documentation](https://github.com/ionic-team/capacitor-keyboard#api).

| Method | iOS | Android | Elsewhere |
| --- | --- | --- | --- |
| `show()` | rejects | yes | rejects |
| `hide()` | yes | yes | rejects |
| `setAccessoryBarVisible({ isVisible })` | yes | rejects | rejects |
| `setScroll({ isDisabled })` | yes | rejects | rejects |
| `setStyle({ style })` | yes | rejects | rejects |
| `setResizeMode({ mode })`, `getResizeMode()` | yes | rejects | rejects |
| `addListener(event, listener)`, `removeAllListeners()` | yes | yes | rejects |

A method a platform does not have rejects with the code `UNIMPLEMENTED`, as upstream's does; on a desktop and in a browser
that is every method, since upstream has no web implementation. The events are `keyboardWillShow`, `keyboardDidShow` (both with
`{ keyboardHeight }`), `keyboardWillHide` and `keyboardDidHide`. They are also dispatched on `window`, with `keyboardHeight`
on the event.

### What differs from Capacitor

- `PluginListenerHandle` is exported from `keyboard-tauri` (Capacitor exports it from `@capacitor/core`).
- The configuration is in `tauri.conf.json`, and an unknown name in it stops the app at startup (a typo is found at once).
- `androidResize` and `insetsHandling: "passthrough"` (above).
- The style and the visibility of the system bars (`SystemBars.setStyle`, `show`, `hide`) are not part of this plugin.
- Another plugin that also sets a window insets listener on the activity's decor view on Android conflicts with this one, as
  it does with `SystemBars`: a view has only one. The same goes for one that sets the padding of `android.R.id.content` for
  the system bars. Use `insetsHandling: "disable"` if the other one is to do the work.

What was changed in the native code and why is in
[docs/TECH-NOTES.md](https://github.com/org-408/keyboard-tauri/blob/develop/docs/TECH-NOTES.md).

## Example

`examples/keyboard-tester` is a chat-like screen (a fixed header, a long list, an input at the bottom) that shows the events,
the sizes the page sees and the safe area. It is also the example of the three steps: its `gen/android` is what
`tauri android init` writes.

```sh
npm install && npm run build
cd examples/keyboard-tester
npx tauri android dev
npx tauri ios init && npx tauri ios dev
# The keyboard over the page, on both:
npx tauri android dev --config src-tauri/tauri.overlay.conf.json
```

## Contributing

Issues and pull requests are welcome. Work happens on `develop`. Please keep the native code as close to upstream as
possible, and run `npm run verify`, `cargo test` and the Android unit tests before opening a pull request
([docs/UPSTREAM.md](https://github.com/org-408/keyboard-tauri/blob/develop/docs/UPSTREAM.md) has the checks and how a new
upstream release is ported).

## License

MIT, except for the iOS source `KeyboardPlugin.swift`, which is derived from a file under the Apache License 2.0 and stays
under it. Portions are derived from `@capacitor/keyboard` (MIT, Copyright 2020-present Ionic) and `@capacitor/android` (MIT,
Copyright (c) 2017-present Drifty Co.); see
[LICENSE](https://github.com/org-408/keyboard-tauri/blob/develop/LICENSE) and
[NOTICE](https://github.com/org-408/keyboard-tauri/blob/develop/NOTICE).
