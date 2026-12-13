// Entry of the bundle for GraalJS: a window of svgdom with the fonts handed in by Java, then the shims and the
// renderer.
import { createSVGWindow, config } from 'svgdom';

config.setFontDir('/fonts/').setFontFamilyMappings({
  'sans-serif': 'Arimo-Regular.ttf',
  Arimo: 'Arimo-Regular.ttf',
  'Arimo-Bold': 'Arimo-Bold.ttf',
});
const window = createSVGWindow();
globalThis.window = window;
globalThis.document = window.document;
for (const name of ['Element', 'SVGElement', 'Node', 'DocumentFragment', 'Event']) {
  if (window[name]) {
    globalThis[name] = window[name];
  }
}
globalThis.getComputedStyle = () => ({});
await import('./shim.js');
await import('./entry.js');
