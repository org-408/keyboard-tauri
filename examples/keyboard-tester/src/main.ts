// A chat-like screen: a fixed header, a long list and an input at the bottom. It shows the keyboard events and the sizes
// the page sees. The app itself has nothing for the keyboard but these calls (the other two places are src-tauri/src/lib.rs
// with the capability, and tauri.conf.json). A call a platform does not have rejects, and the log shows it.
import { Keyboard, KeyboardResize, KeyboardStyle } from 'keyboard-tauri';

const $ = <T extends HTMLElement>(id: string) => document.getElementById(id) as T;

function log(line: string) {
  $('log').textContent = `${line}\n${$('log').textContent}`.slice(0, 4000);
}

async function run(name: string, call: () => Promise<unknown>) {
  try {
    log(`${name}: ${JSON.stringify((await call()) ?? 'ok')}`);
  } catch (error) {
    const { code, message } = error as { code?: string; message?: string };
    log(`${name}: rejected ${code ?? ''} ${message ?? String(error)}`);
  }
}

// The sizes, as the page sees them
const SIDES = ['top', 'right', 'bottom', 'left'];
const probe = document.createElement('div');
probe.style.cssText = 'position:fixed;visibility:hidden;pointer-events:none;';
document.body.append(probe);

function measure(value: (side: string) => string): string {
  for (const side of SIDES) probe.style.setProperty(`padding-${side}`, value(side));
  const style = getComputedStyle(probe);
  return SIDES.map((side) => parseFloat(style.getPropertyValue(`padding-${side}`))).join(' ');
}

let keyboard = '-';
function values() {
  const viewport = window.visualViewport;
  $('values').textContent = [
    `keyboardHeight ${keyboard}  innerHeight ${window.innerHeight}`,
    `visualViewport height ${viewport?.height.toFixed(1)}  offsetTop ${viewport?.offsetTop.toFixed(1)}`,
    `safe area (env) ${measure((side) => `env(safe-area-inset-${side}, 0px)`)}`,
    `safe area (--var) ${measure((side) => `var(--safe-area-inset-${side}, 0px)`)}`,
  ].join('\n');
}
setInterval(values, 250);
values();

// The events, from the plugin's listeners and on `window`
function keyboardHeight(height: number) {
  keyboard = String(height);
  document.querySelector('form')!.style.marginBottom = $<HTMLInputElement>('lift').checked ? `${height}px` : '';
}
await run('addListener', async () => {
  await Keyboard.addListener('keyboardWillShow', (info) => {
    keyboardHeight(info.keyboardHeight);
    log(`keyboardWillShow ${JSON.stringify(info)}`);
  });
  await Keyboard.addListener('keyboardDidShow', (info) => log(`keyboardDidShow ${JSON.stringify(info)}`));
  await Keyboard.addListener('keyboardWillHide', () => {
    keyboardHeight(0);
    log('keyboardWillHide');
  });
  await Keyboard.addListener('keyboardDidHide', () => log('keyboardDidHide'));
});
for (const name of ['keyboardWillShow', 'keyboardDidShow', 'keyboardWillHide', 'keyboardDidHide']) {
  window.addEventListener(name, (event) => {
    log(`window ${name} ${(event as Event & { keyboardHeight?: number }).keyboardHeight ?? ''}`);
  });
}

// The controls
function options(id: string, values: string[], selected: string) {
  for (const value of values) $(id).append(new Option(`${id}: ${value}`, value, false, value === selected));
}
options('resize', Object.values(KeyboardResize), KeyboardResize.Native);
options('style', Object.values(KeyboardStyle), KeyboardStyle.Default);
$('resize').onchange = async () => {
  const mode = $<HTMLSelectElement>('resize').value as KeyboardResize;
  await run(`setResizeMode ${mode}`, () => Keyboard.setResizeMode({ mode }));
  await run('getResizeMode', () => Keyboard.getResizeMode());
};
$('style').onchange = () => {
  const style = $<HTMLSelectElement>('style').value as KeyboardStyle;
  return run(`setStyle ${style}`, () => Keyboard.setStyle({ style }));
};
$('show').onclick = () => {
  $('message').focus();
  return run('show', () => Keyboard.show());
};
$('hide').onclick = () => run('hide', () => Keyboard.hide());
$('accessory').onchange = () => {
  const isVisible = $<HTMLInputElement>('accessory').checked;
  return run(`setAccessoryBarVisible ${isVisible}`, () => Keyboard.setAccessoryBarVisible({ isVisible }));
};
$('scroll').onchange = () => {
  const isDisabled = $<HTMLInputElement>('scroll').checked;
  return run(`setScroll ${isDisabled}`, () => Keyboard.setScroll({ isDisabled }));
};
$('reload').onclick = () => location.reload();

// The list
const list = $('list');
function add(text: string) {
  const p = document.createElement('p');
  p.textContent = text;
  list.append(p);
  list.scrollTop = list.scrollHeight;
}
for (let i = 1; i <= 40; i++) add(`Message ${i}`);
document.querySelector('form')!.onsubmit = (event) => {
  event.preventDefault();
  const input = $<HTMLInputElement>('message');
  if (input.value) add(input.value);
  input.value = '';
};

await run('getResizeMode', () => Keyboard.getResizeMode());
