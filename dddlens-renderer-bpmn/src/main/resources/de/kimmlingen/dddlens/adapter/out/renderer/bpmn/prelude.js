// What GraalJS brings neither as Node.js nor as browser: text coding, structuredClone, setTimeout as a queue.
globalThis.TextDecoder = class {
  constructor(enc = 'utf-8') { this.enc = String(enc).toLowerCase(); }
  decode(buf) {
    const b = buf instanceof Uint8Array ? buf : new Uint8Array(buf.buffer || buf, buf.byteOffset || 0, buf.byteLength);
    let s = '';
    if (this.enc === 'utf-16be' || this.enc === 'utf-16le' || this.enc === 'utf-16') {
      const le = this.enc === 'utf-16le';
      for (let i = 0; i + 1 < b.length; i += 2) s += String.fromCharCode(le ? b[i] | (b[i + 1] << 8) : (b[i] << 8) | b[i + 1]);
      return s;
    }
    if (this.enc === 'utf-8' || this.enc === 'utf8') {
      for (let i = 0; i < b.length;) {
        let c = b[i++];
        if (c > 0x7f) {
          const n = c >= 0xf0 ? 3 : c >= 0xe0 ? 2 : 1;
          c &= n === 3 ? 0x07 : n === 2 ? 0x0f : 0x1f;
          for (let k = 0; k < n; k++) c = (c << 6) | (b[i++] & 0x3f);
        }
        s += String.fromCodePoint(c);
      }
      return s;
    }
    for (let i = 0; i < b.length; i++) s += String.fromCharCode(b[i]);
    return s;
  }
};
const queue = [];
globalThis.setTimeout = (f, ms, ...a) => { queue.push(() => f(...a)); return queue.length; };
globalThis.clearTimeout = () => {};
globalThis.__drain = () => { while (queue.length) queue.shift()(); };
globalThis.TextEncoder = class {
  encode(s = '') {
    const out = [];
    for (const ch of String(s)) {
      let c = ch.codePointAt(0);
      if (c < 0x80) out.push(c);
      else if (c < 0x800) out.push(0xc0 | (c >> 6), 0x80 | (c & 63));
      else if (c < 0x10000) out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63));
      else out.push(0xf0 | (c >> 18), 0x80 | ((c >> 12) & 63), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63));
    }
    return new Uint8Array(out);
  }
};
globalThis.structuredClone = (v) => v === undefined ? v : JSON.parse(JSON.stringify(v));
