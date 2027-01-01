// @capacitor/keyboard: src/index.ts
//
// Capacitor's registerPlugin('Keyboard') becomes the plugin's Tauri commands, and its listeners (`addListener`) Tauri's
// plugin listeners: the Swift and Kotlin plugins `trigger` an event where upstream's call `notifyListeners`. Upstream has no
// web implementation, so off iOS and Android (a PC's webview, a plain browser) every call rejects, as Capacitor's do.
import { addPluginListener } from '@tauri-apps/api/core';

import { ExceptionCode, KeyboardTauriException, getPlatform, invokeCommand } from './bridge.js';
import type { PluginListenerHandle } from './capacitor.js';
import { COMMANDS } from './commands.js';
import type { KeyboardPlugin } from './definitions.js';

const PLUGIN = 'keyboard-tauri';

type Methods = Record<string, (...args: any[]) => Promise<unknown>>;

const listeners = new Set<PluginListenerHandle>();

const native: Methods = {
  addListener: async (eventName: string, listener: (payload: unknown) => void) => {
    const registered = await addPluginListener(PLUGIN, eventName, listener);
    const handle: PluginListenerHandle = {
      remove: async () => {
        listeners.delete(handle);
        await registered.unregister();
      },
    };
    listeners.add(handle);
    return handle;
  },
  removeAllListeners: async () => {
    await Promise.all([...listeners].map((handle) => handle.remove()));
  },
};
for (const [method, command] of Object.entries(COMMANDS)) {
  native[method] = async (options?: unknown) => (await invokeCommand(PLUGIN, command, options)) ?? undefined;
}

/** Where a call goes is decided when it is made, as in Capacitor's registerPlugin (core/src/runtime.ts) */
const plugin: Methods = {};
for (const [method, call] of Object.entries(native)) {
  plugin[method] = async (...args) => {
    if (getPlatform() === 'web') {
      throw new KeyboardTauriException('"Keyboard" plugin is not implemented on web', ExceptionCode.Unimplemented);
    }
    return call(...args);
  };
}

const Keyboard = plugin as unknown as KeyboardPlugin;

export * from './definitions.js';
export type { PluginListenerHandle } from './capacitor.js';
export { Keyboard };
