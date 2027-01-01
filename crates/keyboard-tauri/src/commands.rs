//! The commands. Each passes its arguments, as the page sent them, to the method of the same name in the
//! Swift / Kotlin plugin, and hands back what the plugin returns. The work is @capacitor/keyboard's.

use serde_json::Value;
use tauri::{
  ipc::{InvokeBody, Request},
  AppHandle, Runtime, Webview,
};

use crate::{KeyboardExt, Result};

/// The arguments as the page sent them (the object @capacitor/keyboard's plugin receives)
fn args(request: &Request<'_>) -> Value {
  match request.body() {
    InvokeBody::Json(value) => value.clone(),
    InvokeBody::Raw(_) => Value::Object(Default::default()),
  }
}

macro_rules! commands {
  ($($name:ident => $method:literal),* $(,)?) => {
    $(
      #[tauri::command]
      pub(crate) async fn $name<R: Runtime>(
        app: AppHandle<R>,
        webview: Webview<R>,
        request: Request<'_>,
      ) -> Result<Value> {
        app.keyboard().call(&webview, $method, args(&request)).await
      }
    )*

    pub(crate) fn handler<R: Runtime>() -> impl Fn(tauri::ipc::Invoke<R>) -> bool + Send + Sync + 'static {
      tauri::generate_handler![$($name),*]
    }

    /// (command, method) — the Tauri command and the Swift / Kotlin method it calls
    #[allow(dead_code)]
    pub const COMMANDS: &[(&str, &str)] = &[$((stringify!($name), $method)),*];
  };
}

// KeyboardPlugin (src/definitions.ts), and the plugin listeners of Tauri (`addPluginListener`)
commands! {
  show => "show",
  hide => "hide",
  set_accessory_bar_visible => "setAccessoryBarVisible",
  set_scroll => "setScroll",
  set_style => "setStyle",
  set_resize_mode => "setResizeMode",
  get_resize_mode => "getResizeMode",
  register_listener => "registerListener",
  remove_listener => "removeListener",
}
