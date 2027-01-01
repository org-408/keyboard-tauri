// The little of @capacitor/core that @capacitor/keyboard's TypeScript uses

/** Capacitor's PluginListenerHandle */
export interface PluginListenerHandle {
  remove: () => Promise<void>;
}
