//! The on-screen keyboard for Tauri 2 on iOS and Android.
//!
//! A port of [`@capacitor/keyboard`](https://github.com/ionic-team/capacitor-keyboard) 9.0.0: every method of its
//! `KeyboardPlugin`, with the same names, arguments, results and events, and the insets half of Capacitor's
//! `SystemBars`, which it relies on for Android. The work is done by the Swift and Kotlin/Java plugins in `ios/` and
//! `android/`. Rust only passes each call through. Not an official Tauri plugin.
//!
//! ```rust,ignore
//! tauri::Builder::default()
//!   .plugin(keyboard_tauri::init())
//! ```
//!
//! Allow the commands in a capability with `"keyboard-tauri:default"` (every command), configure it in `tauri.conf.json`
//! ([`Config`]), then use the TypeScript API (`import { Keyboard } from 'keyboard-tauri'`).

use tauri::{
  plugin::{Builder, TauriPlugin},
  Manager, Runtime,
};

#[cfg(desktop)]
mod desktop;
#[cfg(mobile)]
mod mobile;

mod commands;
mod config;
mod error;

pub use config::Config;
pub use error::{Error, Result};

#[cfg(desktop)]
pub use desktop::Keyboard;
#[cfg(mobile)]
pub use mobile::Keyboard;

/// The plugin's name: the Tauri plugin, its permissions (`keyboard-tauri:default`) and the npm package
pub const PLUGIN_NAME: &str = "keyboard-tauri";

/// The commands as (Tauri command, Swift / Kotlin method), in the order of the plugin's methods
pub const COMMANDS: &[(&str, &str)] = commands::COMMANDS;

/// Where the plugin runs: the TypeScript side calls the native plugin on `ios` and `android`, and rejects elsewhere, as
/// @capacitor/keyboard does on the web (it has no web implementation)
pub fn platform() -> &'static str {
  if cfg!(target_os = "ios") {
    "ios"
  } else if cfg!(target_os = "android") {
    "android"
  } else {
    "desktop"
  }
}

/// Access to the plugin from Rust (`app.keyboard()()`)
pub trait KeyboardExt<R: Runtime> {
  fn keyboard(&self) -> &Keyboard<R>;
}

impl<R: Runtime, T: Manager<R>> KeyboardExt<R> for T {
  fn keyboard(&self) -> &Keyboard<R> {
    self.state::<Keyboard<R>>().inner()
  }
}

/// What the plugin needs of the app's configuration besides its own section: the window's background color, for
/// `autoBackdropColor: "auto"` (Capacitor's `backgroundColor`)
#[cfg_attr(not(target_os = "ios"), allow(dead_code))]
fn app_config(config: &tauri::Config) -> serde_json::Value {
  let color = config.app.windows.first().and_then(|w| w.background_color);
  serde_json::json!({ "backgroundColor": color.map(<[u8; 4]>::from) })
}

/// Initializes the plugin
pub fn init<R: Runtime>() -> TauriPlugin<R, Option<Config>> {
  Builder::<R, Option<Config>>::new(PLUGIN_NAME)
    .js_init_script(format!(
      "Object.defineProperty(window, '__KEYBOARD_TAURI__', {{ value: Object.freeze({{ platform: '{}' }}) }});",
      platform()
    ))
    .invoke_handler(commands::handler())
    .setup(|app, api| {
      #[cfg(mobile)]
      let keyboard = mobile::init(app, api)?;
      #[cfg(desktop)]
      let keyboard = desktop::init(app, api)?;
      app.manage(keyboard);
      Ok(())
    })
    .build()
}

#[cfg(test)]
mod tests {
  use super::*;

  /// snake_case as heck (and so Tauri) does it: setResizeMode → set_resize_mode
  fn snake(name: &str) -> String {
    let chars: Vec<char> = name.chars().collect();
    let mut out = String::new();
    for (i, c) in chars.iter().enumerate() {
      if i > 0 && c.is_ascii_uppercase() {
        let prev = chars[i - 1];
        let next_lower = chars.get(i + 1).is_some_and(|n| n.is_ascii_lowercase());
        if prev.is_ascii_lowercase() || (prev.is_ascii_uppercase() && next_lower) {
          out.push('_');
        }
      }
      out.push(c.to_ascii_lowercase());
    }
    out
  }

  #[test]
  fn commands_are_snake_case_of_their_methods() {
    for (command, method) in COMMANDS {
      assert_eq!(*command, snake(method), "{method}");
    }
  }

  #[test]
  fn every_command_once() {
    let mut names: Vec<_> = COMMANDS.iter().map(|(c, _)| *c).collect();
    names.sort();
    names.dedup();
    assert_eq!(names.len(), COMMANDS.len());
    assert_eq!(COMMANDS.len(), 9);
  }

  #[test]
  fn app_config_has_the_window_background() {
    let parse = |windows| -> tauri::Config {
      serde_json::from_value(serde_json::json!({
        "identifier": "com.example.app",
        "app": { "windows": windows },
      }))
      .unwrap()
    };
    assert_eq!(
      app_config(&parse(
        serde_json::json!([{ "backgroundColor": "#102030" }])
      )),
      serde_json::json!({ "backgroundColor": [16, 32, 48, 255] })
    );
    assert_eq!(
      app_config(&parse(serde_json::json!([{}]))),
      serde_json::json!({ "backgroundColor": null })
    );
  }
}
