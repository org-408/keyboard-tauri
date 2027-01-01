use serde::de::DeserializeOwned;
use serde_json::Value;
use tauri::{plugin::PluginApi, AppHandle, Runtime, Webview};

pub fn init<R: Runtime, C: DeserializeOwned>(
  app: &AppHandle<R>,
  _api: PluginApi<R, C>,
) -> crate::Result<Keyboard<R>> {
  Ok(Keyboard(app.clone()))
}

/// @capacitor/keyboard has no web implementation, and a desktop has no on-screen keyboard to control. The TypeScript
/// side never calls these commands there: it rejects as Capacitor does on the web (`index.ts`)
pub struct Keyboard<R: Runtime>(#[allow(dead_code)] AppHandle<R>);

impl<R: Runtime> Keyboard<R> {
  pub async fn call(
    &self,
    _webview: &Webview<R>,
    method: &str,
    _args: Value,
  ) -> crate::Result<Value> {
    Err(crate::Error::Unimplemented(format!(
      "\"Keyboard.{method}()\" is not implemented on desktop"
    )))
  }
}
