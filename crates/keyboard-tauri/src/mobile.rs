use serde::de::DeserializeOwned;
use serde_json::Value;
use tauri::{
  plugin::{PluginApi, PluginHandle},
  AppHandle, Runtime, Webview,
};

#[cfg(target_os = "ios")]
tauri::ios_plugin_binding!(init_plugin_keyboard_tauri);

pub fn init<R: Runtime, C: DeserializeOwned>(
  app: &AppHandle<R>,
  api: PluginApi<R, C>,
) -> crate::Result<Keyboard<R>> {
  #[cfg(target_os = "android")]
  let handle = api.register_android_plugin("com.org408.keyboard.tauri", "KeyboardTauriPlugin")?;
  #[cfg(target_os = "ios")]
  let handle = api.register_ios_plugin(init_plugin_keyboard_tauri)?;
  // `autoBackdropColor: "auto"` uses the app's background color, which is outside the plugin's own configuration
  #[cfg(target_os = "ios")]
  handle.run_mobile_plugin::<()>("setAppConfig", crate::app_config(app.config()))?;
  #[cfg(not(target_os = "ios"))]
  let _ = app;
  Ok(Keyboard(handle))
}

/// Passes each call to the Swift / Kotlin plugin as it came from the page (the shapes are the Capacitor plugin's, not
/// Rust's)
pub struct Keyboard<R: Runtime>(PluginHandle<R>);

impl<R: Runtime> Keyboard<R> {
  pub async fn call(
    &self,
    webview: &Webview<R>,
    method: &str,
    args: Value,
  ) -> crate::Result<Value> {
    open_channels(&args, webview);
    let value: Value = self.0.run_mobile_plugin_async(method, args).await?;
    crate::error::from_native(value)
  }
}

/// The page's channel in the arguments (an event listener's), opened so the plugin can send on it: what Tauri does for
/// the commands it hands to a plugin without a Rust command
fn open_channels<R: Runtime>(args: &Value, webview: &Webview<R>) {
  use std::str::FromStr;
  let Value::Object(map) = args else { return };
  for id in map.values().filter_map(Value::as_str) {
    if let Ok(id) = tauri::ipc::JavaScriptChannelId::from_str(id) {
      let _ = id.channel_on::<R, ()>(webview.clone());
    }
  }
}
