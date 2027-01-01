// The Tauri command for each method of the plugin, in the order of build.rs: the method's name in snake_case. Keep in step
// with build.rs, src/commands.rs and permissions/default.toml (__tests__/apiParity.test.ts). `registerListener` /
// `removeListener` are Tauri's, for `addPluginListener`.
export const COMMANDS: Record<string, string> = {
  show: 'show',
  hide: 'hide',
  setAccessoryBarVisible: 'set_accessory_bar_visible',
  setScroll: 'set_scroll',
  setStyle: 'set_style',
  setResizeMode: 'set_resize_mode',
  getResizeMode: 'get_resize_mode',
};
