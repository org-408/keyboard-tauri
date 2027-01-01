// What ships to crates.io and npm comes from crates/keyboard-tauri, so the README and the license files are copied there.
import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';

const read = (path: string) => readFileSync(new URL(`../${path}`, import.meta.url), 'utf8');

describe('published packages', () => {
  it.each(['README.md', 'LICENSE', 'LICENSE-APACHE', 'NOTICE'])('carry the root %s', (file) => {
    expect(read(`crates/keyboard-tauri/${file}`)).toBe(read(file));
  });

  it('use absolute links in the README (relative ones break on the registries)', () => {
    const relative = [...read('README.md').matchAll(/\]\((?!https?:|#)([^)]+)\)/g)].map((match) => match[1]);
    expect(relative).toEqual([]);
  });
});
