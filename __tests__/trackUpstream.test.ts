import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';

// @ts-expect-error plain JavaScript helper
import { PACKAGES, label, ourVersions, pickReleases } from '../scripts/track-upstream.mjs';

describe('track-upstream', () => {
  it('tracks the versions the parity test reads', () => {
    for (const name of PACKAGES as string[]) {
      const installed = readFileSync(join(__dirname, '..', 'node_modules', name, 'package.json'), 'utf8');
      expect(ourVersions()[name]).toBe(JSON.parse(installed).version);
    }
  });

  it('follows our major and reports a newer one', () => {
    const versions = ['8.0.6', '9.0.0-next.4', '9.0.0', '9.0.1', '9.0.10', '10.0.0-next.1', '10.0.0'];
    expect(pickReleases(versions, '9.0.0')).toEqual({ latest: '9.0.10', newerMajor: '10.0.0' });
    expect(pickReleases(versions, '10.0.0')).toEqual({ latest: '10.0.0', newerMajor: undefined });
  });

  it('names the pair of versions', () => {
    expect(label({ '@capacitor/keyboard': '9.0.0', '@capacitor/android': '9.0.0' })).toBe('9.0.0');
    expect(label({ '@capacitor/keyboard': '9.0.0', '@capacitor/android': '9.1.0' })).toBe('9.0.0-android-9.1.0');
  });
});
