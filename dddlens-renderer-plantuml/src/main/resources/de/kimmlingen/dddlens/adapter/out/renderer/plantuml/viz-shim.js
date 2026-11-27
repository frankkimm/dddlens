var self = globalThis; var location = { href: 'file:///viz.js' };
class TextDecoder {
  decode(input) {
    if (!input) return '';
    const b = input instanceof Uint8Array ? input : new Uint8Array(input.buffer || input);
    let out = '', i = 0;
    while (i < b.length) {
      let c = b[i++];
      if (c < 0x80) { out += String.fromCharCode(c); continue; }
      let n = c >= 0xF0 ? 3 : c >= 0xE0 ? 2 : 1;
      c &= (0x3F >> n);
      while (n-- > 0) c = (c << 6) | (b[i++] & 0x3F);
      out += String.fromCodePoint(c);
    }
    return out;
  }
}
class TextEncoder {
  encode(s) {
    const out = [];
    for (const ch of s) {
      let c = ch.codePointAt(0);
      if (c < 0x80) out.push(c);
      else if (c < 0x800) out.push(0xC0 | c >> 6, 0x80 | c & 63);
      else if (c < 0x10000) out.push(0xE0 | c >> 12, 0x80 | c >> 6 & 63, 0x80 | c & 63);
      else out.push(0xF0 | c >> 18, 0x80 | c >> 12 & 63, 0x80 | c >> 6 & 63, 0x80 | c & 63);
    }
    return new Uint8Array(out);
  }
  encodeInto(s, dest) {
    const bytes = this.encode(s);
    const n = Math.min(bytes.length, dest.length);
    dest.set(bytes.subarray(0, n));
    return { read: s.length, written: n };
  }
}
globalThis.TextDecoder = TextDecoder; globalThis.TextEncoder = TextEncoder;
// Fixed pseudo-random sequence: Graphviz needs no real randomness, and a fixed one keeps the images deterministic.
var __seed = 42;
globalThis.crypto = { getRandomValues(array) { for (let i = 0; i < array.length; i++) { __seed = (__seed * 1103515245 + 12345) % 2147483648; array[i] = __seed & 0xFF; } return array; } };
