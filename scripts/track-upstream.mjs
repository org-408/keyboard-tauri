// Follows the two upstream packages: @capacitor/keyboard, and @capacitor/android for its SystemBars.java.
//
//   node scripts/track-upstream.mjs           show where we are against the latest releases of the major we port
//   node scripts/track-upstream.mjs --apply   move our pins (devDependencies in package.json, which the parity test reads)
//
// The sources are NOT touched: when upstream's API or Android code changed, the parity test fails and the port is done by
// hand (docs/UPSTREAM.md).
import { readFileSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const PACKAGE_JSON = new URL('../package.json', import.meta.url);
export const PACKAGES = ['@capacitor/keyboard', '@capacitor/android'];

export const ourVersions = () => {
  const { devDependencies } = JSON.parse(readFileSync(PACKAGE_JSON, 'utf8'));
  return Object.fromEntries(PACKAGES.map((name) => [name, devDependencies[name]]));
};

/** Numeric order of two `x.y.z` releases */
const compare = (a, b) => {
  const [x, y] = [a, b].map((v) => v.split('.').map(Number));
  return x[0] - y[0] || x[1] - y[1] || x[2] - y[2];
};

/** From all published versions: the latest release of our major, and the latest of a newer major if there is one */
export function pickReleases(versions, ours) {
  const major = (v) => Number(v.split('.')[0]);
  const releases = versions.filter((v) => /^\d+\.\d+\.\d+$/.test(v)).sort(compare);
  const latest = releases.filter((v) => major(v) === major(ours)).at(-1) ?? ours;
  const newest = releases.at(-1);
  return { latest, newerMajor: newest && major(newest) > major(ours) ? newest : undefined };
}

/** One name for the pair, used for the branch: the keyboard's version, and Capacitor's when it is another one */
export const label = (versions) => {
  const [keyboard, android] = PACKAGES.map((name) => versions[name]);
  return keyboard === android ? keyboard : `${keyboard}-android-${android}`;
};

async function main() {
  const ours = ourVersions();
  const latest = {};
  const warnings = [];
  for (const name of PACKAGES) {
    const response = await fetch(`https://registry.npmjs.org/${name}`);
    if (!response.ok) throw new Error(`${name}: ${response.status}`);
    const releases = pickReleases(Object.keys((await response.json()).versions), ours[name]);
    latest[name] = releases.latest;
    if (releases.newerMajor) warnings.push(`warning: ${name} ${releases.newerMajor} is a new major: port it by hand`);
  }
  console.log(`upstream: ${label(ours)} (ours) -> ${label(latest)}`);
  const moved = PACKAGES.filter((name) => ours[name] !== latest[name]);
  for (const name of moved) console.log(`  ${name}: ${ours[name]} -> ${latest[name]}`);
  if (moved.length === 0) console.log('up to date');
  for (const warning of warnings) console.log(warning);
  if (process.argv.includes('--apply') && moved.length > 0) {
    const manifest = JSON.parse(readFileSync(PACKAGE_JSON, 'utf8'));
    Object.assign(manifest.devDependencies, latest);
    writeFileSync(PACKAGE_JSON, `${JSON.stringify(manifest, null, 2)}\n`);
  }
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  main().catch((error) => {
    console.error(error);
    process.exit(1);
  });
}
