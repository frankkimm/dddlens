import * as fk from '../node_modules/fontkit/dist/browser-module.mjs';
export * from '../node_modules/fontkit/dist/browser-module.mjs';
export function openSync(filename) {
  const name = String(filename).replace(/^.*\//, '');
  const bytes = globalThis.__fonts && globalThis.__fonts[name];
  if (!bytes) throw new Error('font not provided: ' + name);
  return fk.create(bytes);
}
