// An app does three things: register the plugin (and allow it), configure it in tauri.conf.json, and import it. The tester
// is the example of that, so nothing about the keyboard may be needed anywhere else in it.
import { readdirSync, readFileSync, statSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';

const tester = join(__dirname, '../examples/keyboard-tester');
const android = join(tester, 'src-tauri/gen/android');
const read = (path: string) => readFileSync(path, 'utf8');
const files = (dir: string, pattern: RegExp) =>
  readdirSync(dir, { recursive: true })
    .map(String)
    .filter(
      (file) => pattern.test(file) && !/(^|[\\/])(build|\.gradle|\.tauri|generated|assets|jniLibs)[\\/]/.test(file),
    )
    .map((file) => join(dir, file))
    .filter((file) => statSync(file).isFile());

describe('the app has nothing for the keyboard but the plugin', () => {
  it('src-tauri/gen: no keyboard or insets code, as `tauri android init` writes it', () => {
    const sources = files(android, /\.(kt|kts|java|xml|gradle|pro)$/);
    expect(sources.some((file) => file.endsWith('MainActivity.kt'))).toBe(true);
    expect(sources.some((file) => file.endsWith('AndroidManifest.xml'))).toBe(true);
    for (const file of sources) {
      const source = read(file)
        // The app's own name, and Tauri's template: `keyboard` here is a hardware keyboard being connected
        .replace(/keyboard[-_]?tester/g, '')
        .replace(/keyboard-tauri|keyboard_tauri/g, '')
        .replace('orientation|keyboardHidden|keyboard|screenSize', '');
      expect(source, file).not.toMatch(/keyboard|inset|softInput|\bime\b|visualViewport|viewport-fit/i);
    }
  });

  it('the page does not ask which system it runs on', () => {
    for (const file of files(join(tester, 'src'), /\.ts$/)) {
      expect(read(file), file).not.toMatch(
        /userAgent|navigator|platform\(|getPlatform|plugin-os|__TAURI|isTauri|android|\bios\b|iphone/i,
      );
    }
  });

  it('the Rust side only registers the plugin', () => {
    const lib = read(join(tester, 'src-tauri/src/lib.rs'));
    expect(lib.match(/keyboard_tauri/g)).toHaveLength(1);
    expect(lib).toContain('.plugin(keyboard_tauri::init())');
    expect(JSON.parse(read(join(tester, 'src-tauri/capabilities/default.json'))).permissions).toContain(
      'keyboard-tauri:default',
    );
  });
});
