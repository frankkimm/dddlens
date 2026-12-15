// Screenshots of the web UI for the README and the GitHub Pages, light and dark, in docs/images/screenshots:
//   node e2e/screenshots.mjs [<motif> …]     from dddlens-ui/src/main/web-app, after mvn -Pui install
// Starts the web UI over the workspace of "serve.mjs screenshots" (dddlens itself, the workers of its process, its
// chart and the cargo example dddsample at a fixed commit), opens every motif in Chromium at the size of a desktop
// (the process: the middle column of a wider window), in English, and writes <motif>.png and <motif>-dark.png, all
// 1440 × 900 pixels. The run with images takes some minutes; the same state of
// this repository gives the same pictures. A build with a Maven repository of its own sets DDDLENS_PROBE_M2_TAIL as
// for the probes.
import { spawn, spawnSync } from 'node:child_process';
import { mkdirSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from '@playwright/test';

const here = dirname(fileURLToPath(import.meta.url));
const output = resolve(here, '../../../../../docs/images/screenshots');
// next to the ports of the probes (8690 … 8700, see README.md of e2e)
const port = 8689;
const base = `http://127.0.0.1:${port}`;

/** Finds the first object in a JSON tree that the predicate accepts. */
function find(json, accept) {
  if (json && typeof json === 'object') {
    if (!Array.isArray(json) && accept(json)) {
      return json;
    }
    for (const value of Object.values(json)) {
      const found = find(value, accept);
      if (found) {
        return found;
      }
    }
  }
  return undefined;
}

/** Reads an endpoint of the interface of the web UI. */
async function api(path) {
  const response = await fetch(base + path);
  if (!response.ok) {
    throw new Error(`${path}: ${response.status}`);
  }
  return response.json();
}

/** Size of every picture. */
const PICTURE = { width: 1440, height: 900 };

/** The motifs: each gives the address of its view and, optionally, how to take the picture (see take). */
const motifs = {
  // the system of dddlens drawn by itself: its applications, the browser application and their relations
  system: async () => ({ path: '/system' }),
  // the process that brings the architecture documentation up to date, its steps bound to the Java workers. Its
  // drawing is wide and flat: in the window of the other motifs it fills only the width of the middle column, so the
  // picture shows that column of a wider window, where the drawing takes the whole width. The notes about variables
  // above the drawing are left out of the picture; the view shows them as always.
  process: async () => {
    const processes = await api('/api/query/apps/dddlens-process-worker/processes');
    const process = find(processes, (entry) => typeof entry.id === 'string'
      && entry.id.includes('architekturdokumentation-aktualisieren'));
    if (!process) {
      throw new Error('no process architekturdokumentation-aktualisieren');
    }
    return { path: `/app/dddlens-process-worker/process/${encodeURIComponent(process.id)}`, column: true,
      hide: '.main p.note.warn' };
  },
  // the chart of dddlens: its resources in an environment and their values
  operations: async () => ({ path: '/deployment/docker-desktop/dddlens' }),
  // a use case of the cargo example from its callers through the domain to its repositories; the path of a use case
  // of dddlens itself is too long for one picture
  'use-case': async () => {
    const application = await api('/api/query/apps/dddsample');
    const useCase = find(application, (entry) => typeof entry.id === 'string' && /BookingService$/.test(entry.id));
    if (!useCase) {
      throw new Error('no use case BookingService in dddsample');
    }
    return { path: `/app/dddsample/usecase/${encodeURIComponent(useCase.id)}` };
  },
  // the aggregate Cargo of the cargo example
  aggregate: async () => {
    const types = await api('/api/query/apps/dddsample/types?q=Cargo');
    const cargo = find(types, (entry) => typeof entry.id === 'string' && /(^|\.)Cargo$/.test(entry.id));
    if (!cargo) {
      throw new Error('no type Cargo in dddsample');
    }
    return { path: `/app/dddsample/type/${encodeURIComponent(cargo.id)}` };
  },
};

/** Margin around the middle column in a picture of the column. */
const MARGIN = 10;

/** Opens a view in a window of the given size and waits until its images are drawn. */
async function open(browser, path, scheme, viewport) {
  const page = await browser.newPage({ viewport, deviceScaleFactor: 1, colorScheme: scheme, locale: 'en-US' });
  // the browser application routes after the hash
  await page.goto(`${base}/#${path}`, { waitUntil: 'networkidle' });
  // images of diagrams and models load after the page; fonts and the layout settle
  await page.waitForTimeout(1500);
  return page;
}

/**
 * Takes the picture of a motif: the window at the size of the picture, or with "column" the middle column of a
 * window wide enough for that column to fill the picture. The window is as high as needed for the drawings to reach
 * their largest height. "hide" names elements left out of the picture.
 */
async function take(browser, shot, scheme, file) {
  if (!shot.column) {
    const page = await open(browser, shot.path, scheme, PICTURE);
    await page.screenshot({ path: file, animations: 'disabled' });
    await page.close();
    return;
  }
  // the side columns keep their width: the window grows by what the middle column lacks; a second window of that
  // size draws everything at its final width, so that the drawing fits it from the start
  const probe = await open(browser, shot.path, scheme, { width: 2000, height: 1300 });
  const measured = await probe.locator('main.main').boundingBox();
  await probe.close();
  const viewport = { width: 2000 + PICTURE.width - 2 * MARGIN - Math.round(measured.width), height: 1300 };
  const page = await open(browser, shot.path, scheme, viewport);
  if (shot.hide) {
    await page.addStyleTag({ content: `${shot.hide} { display: none !important; }` });
    await page.waitForTimeout(300);
  }
  const column = await page.locator('main.main').boundingBox();
  await page.screenshot({ path: file, animations: 'disabled', clip: { x: column.x - MARGIN, y: column.y - MARGIN,
    width: PICTURE.width, height: PICTURE.height } });
  await page.close();
}

/** Waits until the server answers. */
async function ready(server) {
  const until = Date.now() + 30 * 60_000;
  while (Date.now() < until) {
    if (server.exitCode !== null) {
      throw new Error(`the web UI ended with ${server.exitCode}`);
    }
    try {
      if ((await fetch(`${base}/api/query/status`)).ok) {
        return;
      }
    } catch {
      // not yet listening
    }
    await new Promise((resolve) => setTimeout(resolve, 2000));
  }
  throw new Error('the web UI did not start');
}

const chosen = process.argv.slice(2);
for (const name of chosen) {
  if (!motifs[name]) {
    console.error(`Unknown motif ${name}; known: ${Object.keys(motifs).join(', ')}`);
    process.exit(2);
  }
}
mkdirSync(output, { recursive: true });
const server = spawn(process.execPath, [join(here, 'serve.mjs'), 'screenshots', String(port)], { stdio: 'inherit' });
let failed = false;
try {
  await ready(server);
  const browser = await chromium.launch();
  try {
    for (const [name, motif] of Object.entries(motifs)) {
      if (chosen.length && !chosen.includes(name)) {
        continue;
      }
      const shot = await motif();
      for (const scheme of ['light', 'dark']) {
        const file = join(output, `${name}${scheme === 'dark' ? '-dark' : ''}.png`);
        await take(browser, shot, scheme, file);
        console.log(`${file}  ${shot.path}`);
      }
    }
  } finally {
    await browser.close();
  }
} catch (error) {
  console.error(error.message);
  failed = true;
} finally {
  // with its web UI: on Windows a killed node process leaves its children running
  if (process.platform === 'win32') {
    spawnSync('taskkill', ['/pid', String(server.pid), '/t', '/f'], { stdio: 'ignore' });
  } else {
    server.kill();
  }
}
process.exit(failed ? 1 : 0);
