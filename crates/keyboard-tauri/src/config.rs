use serde::Deserialize;

/// `plugins["keyboard-tauri"]` of `tauri.conf.json`. Every key is optional.
///
/// The names, values and defaults are upstream's: `Keyboard` and the insets part of `SystemBars` in Capacitor's
/// `capacitor.config`. Only `androidResize` and the value `passthrough` are this plugin's own. The Swift and Kotlin plugins read the same JSON and
/// handle an unknown value as upstream does; this type documents it and stops the app at startup on a wrong type or an
/// unknown key.
#[derive(Debug, Default, Clone, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct Config {
  /// iOS. How the app is resized when the keyboard appears: `native` (default), `body`, `ionic` or `none`
  pub resize: Option<String>,
  /// iOS. The keyboard's style: `DARK` or `LIGHT`; without it, the device's appearance
  pub style: Option<String>,
  /// Android. Has no effect together with the insets handling this plugin always includes, as in Capacitor 8 and later
  pub resize_on_full_screen: Option<bool>,
  /// iOS. The color behind the keyboard: `off` (default), `auto` (`backgroundColor` of the first window in
  /// `tauri.conf.json`, otherwise the page's) or `dom` (the background of the page's `body`)
  pub auto_backdrop_color: Option<String>,
  /// Android (`SystemBars`). Who keeps the page clear of the system bars and the keyboard: `native` (default), `css`
  /// (also sets the `--safe-area-inset-*` variables), `disable`, or this plugin's own `passthrough` (the page itself, on
  /// every WebView version, with those variables)
  pub insets_handling: Option<String>,
  /// Android (`SystemBars`). `cover` if the page has `viewport-fit=cover`: avoids a layout shift at startup
  pub initial_viewport_fit_value_hint: Option<String>,
  /// Android, not upstream's. `none` lets the keyboard lie over the page without resizing it, what
  /// `windowSoftInputMode="adjustNothing"` does in a Capacitor app's manifest. `native` (default) changes nothing
  pub android_resize: Option<String>,
}

#[cfg(test)]
mod tests {
  use super::*;
  use serde_json::json;

  fn parse(value: serde_json::Value) -> Result<Option<Config>, serde_json::Error> {
    serde_json::from_value(value)
  }

  #[test]
  fn no_configuration() {
    assert_eq!(parse(json!(null)).unwrap(), None);
    assert_eq!(parse(json!({})).unwrap(), Some(Config::default()));
  }

  #[test]
  fn every_key() {
    let config = parse(json!({
      "resize": "body",
      "style": "DARK",
      "resizeOnFullScreen": true,
      "autoBackdropColor": "dom",
      "insetsHandling": "css",
      "initialViewportFitValueHint": "cover",
      "androidResize": "none",
    }))
    .unwrap()
    .unwrap();
    assert_eq!(config.resize.as_deref(), Some("body"));
    assert_eq!(config.resize_on_full_screen, Some(true));
    assert_eq!(config.android_resize.as_deref(), Some("none"));
  }

  #[test]
  fn a_misspelt_key_is_an_error() {
    assert!(parse(json!({ "resise": "body" })).is_err());
  }
}
