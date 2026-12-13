// Adds to svgdom what bpmn-js needs: class lists, data sets, transform lists, text measuring.
(function (w) {
  const E = w.Element.prototype;
  if (!('classList' in E)) {
    Object.defineProperty(E, 'classList', { get() {
      const el = this;
      const read = () => (el.getAttribute('class') || '').split(/\s+/).filter(Boolean);
      const write = (l) => el.setAttribute('class', l.join(' '));
      return {
        add: (...n) => { const l = read(); n.forEach(x => l.includes(x) || l.push(x)); write(l); },
        remove: (...n) => write(read().filter(x => !n.includes(x))),
        contains: (n) => read().includes(n),
        toggle: (n, f) => { const has = read().includes(n); const want = f === undefined ? !has : f; if (want && !has) write([...read(), n]); if (!want && has) write(read().filter(x => x !== n)); return want; },
        get length() { return read().length; },
        item: (i) => read()[i] ?? null,
        toString: () => read().join(' ')
      };
    } });
  }
})(globalThis.window);
(function (w) {
  const M = w.SVGMatrix;
  globalThis.SVGMatrix = M;
  const mat = (a, b, c, d, e, f) => { const m = new M(); Object.assign(m, { a, b, c, d, e, f }); return m; };
  function T(m) { this.matrix = m || new M(); this.type = 1; this.angle = 0; }
  T.prototype.setMatrix = function (m) { this.matrix = mat(m.a, m.b, m.c, m.d, m.e, m.f); this.type = 1; };
  T.prototype.setTranslate = function (x, y) { this.matrix = mat(1, 0, 0, 1, x, y); this.type = 2; };
  T.prototype.setScale = function (x, y) { this.matrix = mat(x, 0, 0, y, 0, 0); this.type = 3; };
  T.prototype.setRotate = function (a, cx, cy) { this.matrix = new M().translate(cx, cy).rotate(a).translate(-cx, -cy); this.type = 4; this.angle = a; };
  globalThis.SVGTransform = T;
  const lists = new WeakMap();
  function list(el) {
    let l = lists.get(el);
    if (l) return l;
    const items = [];
    const sync = () => {
      if (!items.length) { el.removeAttribute('transform'); return; }
      const m = items.reduce((acc, t) => acc.multiply(t.matrix), new M());
      el.setAttribute('transform', `matrix(${m.a},${m.b},${m.c},${m.d},${m.e},${m.f})`);
    };
    l = {
      get numberOfItems() { return items.length; },
      clear() { items.length = 0; sync(); },
      appendItem(t) { items.push(t); sync(); return t; },
      getItem(i) { return items[i]; },
      initialize(t) { items.length = 0; items.push(t); sync(); return t; },
      consolidate() {
        if (!items.length) return null;
        const m = items.reduce((acc, t) => acc.multiply(t.matrix), new M());
        const t = new T(m); items.length = 0; items.push(t); sync(); return t;
      },
      createSVGTransformFromMatrix(m) { const t = new T(); t.setMatrix(m); return t; }
    };
    lists.set(el, l);
    return l;
  }
  const G = Object.getPrototypeOf(w.document.createElementNS('http://www.w3.org/2000/svg', 'g'));
  let p = G;
  while (p && !Object.getOwnPropertyDescriptor(p, 'transform')) p = Object.getPrototypeOf(p);
  Object.defineProperty(p || G, 'transform', { configurable: true, get() { return { baseVal: list(this) }; } });
  const S = Object.getPrototypeOf(w.document.createElementNS('http://www.w3.org/2000/svg', 'svg'));
  S.createSVGTransform = function () { return new T(); };
  S.createSVGTransformFromMatrix = function (m) { const t = new T(); t.setMatrix(m); return t; };
})(globalThis.window);
(function (w) {
  const d = w.document;
  const NS = 'http://www.w3.org/2000/svg';
  const svg = d.createElementNS(NS, 'svg');
  d.documentElement.appendChild(svg);
  const ctx = {
    font: '12px sans-serif',
    measureText(text) {
      const m = /(\d+(?:\.\d+)?)px\s+(.*)$/.exec(this.font) || [0, '12', 'sans-serif'];
      const t = d.createElementNS(NS, 'text');
      t.setAttribute('font-size', m[1]);
      t.setAttribute('font-family', 'sans-serif');
      if (/bold/.test(this.font)) t.setAttribute('font-weight', 'bold');
      t.textContent = text;
      svg.appendChild(t);
      const b = t.getBBox();
      svg.removeChild(t);
      const size = parseFloat(m[1]);
      return { width: b.width, fontBoundingBoxAscent: size * 0.9, fontBoundingBoxDescent: size * 0.25 };
    }
  };
  const create = d.createElement.bind(d);
  d.createElement = function (name) {
    const el = create(name);
    if (String(name).toLowerCase() === 'canvas') el.getContext = () => ctx;
    return el;
  };
})(globalThis.window);
(function (w) {
  const E = w.Element.prototype;
  if (!('dataset' in E)) {
    const attr = (k) => 'data-' + String(k).replace(/[A-Z]/g, (c) => '-' + c.toLowerCase());
    Object.defineProperty(E, 'dataset', { get() {
      const el = this;
      return new Proxy({}, {
        get: (_, k) => typeof k === 'string' ? (el.getAttribute(attr(k)) ?? undefined) : undefined,
        set: (_, k, v) => { el.setAttribute(attr(k), String(v)); return true; },
        deleteProperty: (_, k) => { el.removeAttribute(attr(k)); return true; },
        has: (_, k) => el.hasAttribute(attr(k))
      });
    } });
  }
})(globalThis.window);
(function (w) {
  const N = w.Node.prototype;
  if (!N.hasAttributes) N.hasAttributes = function () { return !!(this.attributes && this.attributes.length); };
})(globalThis.window);
(function (w) {
  const probe = w.document.createElementNS('http://www.w3.org/2000/svg', 'g');
  probe.setAttribute('x', '1');
  const a = probe.attributes;
  const proto = Object.getPrototypeOf(a);
  if (typeof a.item !== 'function') {
    Object.defineProperty(proto, 'item', { configurable: true, value: function (i) { return this[i] ?? null; } });
  }
})(globalThis.window);
