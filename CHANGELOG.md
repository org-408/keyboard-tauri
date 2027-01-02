# Changelog

## 0.1.1

- Android: `insetsHandling: "passthrough"`, which Capacitor does not have. The page reaches under the system bars on every WebView
  version, and the plugin gives it the measured insets as `--safe-area-inset-*`, not cut to whole pixels. The veil behind the three navigation
  buttons is turned off. With `native` and `css`
  a WebView before 140 shows the window's background behind the bars. The default (`native`) has not changed.

## 0.1.0 (2027-01-01)

First release: `@capacitor/keyboard` 9.0.0 and the insets half of `SystemBars` of `@capacitor/android` 9.0.0.
