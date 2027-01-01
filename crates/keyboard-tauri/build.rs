// The commands: one per method of @capacitor/keyboard (KeyboardPlugin), plus the two Tauri's plugin listeners use. Keep in
// step with src/commands.rs, guest-js/commands.ts and permissions/default.toml (__tests__/apiParity.test.ts checks).
const COMMANDS: &[&str] = &[
  "show",
  "hide",
  "set_accessory_bar_visible",
  "set_scroll",
  "set_style",
  "set_resize_mode",
  "get_resize_mode",
  "register_listener",
  "remove_listener",
];

fn main() {
  tauri_plugin::Builder::new(COMMANDS)
    .android_path("android")
    .ios_path("ios")
    .build();
}
