// Starts the web UI for the probes.
//   node serve.mjs workspace <port>  runs the example workspace without builds, adds an application that never ran
//                                    and serves it
//   node serve.mjs edit <port>       copies the configurations of some examples into target/e2e-edit, so that the
//                                    probes of corrections may change them, runs that workspace and serves it
//   node serve.mjs history <port>    builds a workspace in target/e2e-history whose repository holds three states of
//                                    an application, the third with a new use case and table, and serves it
//   node serve.mjs wizard <port>     copies an example twice into target/e2e-wizard/projects and serves the UI without
//                                    a workspace, for the probes of the wizard
//   node serve.mjs frontend <port>   runs the web shop with the two services it calls in target/e2e-frontend and
//                                    serves it, for the probes of frontends
//   node serve.mjs events <port>     runs the stock service with its AsyncAPI description and two external systems in
//                                    target/e2e-events and serves it, for the probes of contract channels
//   node serve.mjs empty <port>      serves the UI without a workspace (start page)
// The jar comes from DDDLENS_UI_JAR or dddlens-ui/target, the examples from DDDLENS_EXAMPLES or dddlens-examples.
import { spawn, spawnSync } from 'node:child_process';
import { chmodSync, cpSync, existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const [mode, port] = process.argv.slice(2);
const target = resolve(here, '../../../../target');
const jar = process.env.DDDLENS_UI_JAR ?? join(target, readdirSync(target)
  .find((name) => /^dddlens-ui-.*\.jar$/.test(name) && !name.startsWith('original-')));
const examples = process.env.DDDLENS_EXAMPLES ?? resolve(here, '../../../../../dddlens-examples');
const workspace = join(examples, 'ui-workspace');

/** The workspace of the probes: the example plus an application that has never run. */
export const probeWorkspace = join(workspace, 'e2e-workspace.yaml');

/** The workspace of the probes of corrections, with its own copies of the configurations. */
// the probes keep their own log of the server instead of the one of the user
const LOG = `-Ddddlens.log=${join(target, 'e2e-log', 'server.log')}`;

export const editFolder = join(target, 'e2e-edit');

/** The workspace of the probes of the history. */
export const historyFolder = join(target, 'e2e-history');

/** The folder of the probes of the wizard: projects to add and the documentation folder it creates. */
export const wizardFolder = join(target, 'e2e-wizard');

/** The folder of the probes of frontends: the workspace of the web shop and the services it calls. */
export const frontendFolder = join(target, 'e2e-frontend');

/** The folder of the probes of events: the workspace of the stock service with its contract. */
export const eventsFolder = join(target, 'e2e-events');

/** Removes a folder, also the files Git marks as read-only, which Windows and mvn clean would refuse to delete. */
function removeTree(folder) {
  if (!existsSync(folder)) {
    return;
  }
  for (const entry of readdirSync(folder, { recursive: true, withFileTypes: true })) {
    if (entry.isFile()) {
      chmodSync(join(entry.parentPath, entry.name), 0o666);
    }
  }
  rmSync(folder, { recursive: true, force: true });
}

/** Writes the workspace of the probes of corrections: order without two of its single assignments, shop with its
 *  parts, markers with roles from the code, adapters with another role for the read model the analysis proposes and fragile, a
 *  copy of order whose sources a probe takes away. */
function editWorkspace() {
  removeTree(editFolder);
  mkdirSync(editFolder, { recursive: true });
  const config = (name) => readFileSync(join(examples, name, 'dddlens.yaml'), 'utf8').replace(/\r\n/g, '\n');
  const order = config('order-spring')
    .replace('  - { class: application.Payments, role: SECONDARY_PORT }\n', '')
    .replace('  - { class: application.OrderEvents, role: SECONDARY_PORT }\n', '');
  writeFileSync(join(editFolder, 'order.yaml'), order);
  writeFileSync(join(editFolder, 'fragile.yaml'), order);
  writeFileSync(join(editFolder, 'shop.yaml'), config('shop-contexts'));
  writeFileSync(join(editFolder, 'markers.yaml'), config('order-markers'));
  // rules: the shop with a rule that matches nothing and one that the rule for identities hides everywhere
  writeFileSync(join(editFolder, 'rules.yaml'), config('shop-contexts').replace(
    '  - { id: services, package: application, nameSuffix: Service, role: APPLICATION_SERVICE }\n',
    '  - { id: services, package: application, nameSuffix: Service, role: APPLICATION_SERVICE }\n'
    + '  - { id: nothing, package: nowhere, role: ENTITY }\n'
    + '  - { id: hidden, package: domain, kind: record, nameSuffix: Id, role: VALUE_OBJECT }\n'));
  // the read model with another role: the conventions would give it its role without the entry, so the analysis
  // proposes a change only for a role that differs
  writeFileSync(join(editFolder, 'adapters.yaml'), config('order-adapters')
    .replace('  - { class: application.model.OrderSummary, role: READ_MODEL, projectionOf: [domain.Order] }\n',
      '  - { class: application.model.OrderSummary, role: VALUE_OBJECT }\n'));
  // modules: the shop cut into Maven modules by subject, without parts, for the proposal from the modules
  writeFileSync(join(editFolder, 'modules.yaml'), config('shop-modules'));
  cpSync(join(examples, 'order-spring', 'src'), join(editFolder, 'fragile', 'src'), { recursive: true });
  cpSync(join(examples, 'order-spring', 'pom.xml'), join(editFolder, 'fragile', 'pom.xml'));
  const app = (name, directory) => `  - name: ${name}\n    version: 1.0.0\n    directory: ${directory.replaceAll('\\', '/')}\n`
    + `    source: sources\n    config: ${name}.yaml\n    output: out/${name}\n`;
  writeFileSync(join(editFolder, 'dddlens-workspace.yaml'), 'version: 1\nsystem:\n  output: out/system\napplications:\n'
    + app('order', join(examples, 'order-spring')) + app('shop', join(examples, 'shop-contexts'))
    + app('markers', join(examples, 'order-markers')) + app('adapters', join(examples, 'order-adapters'))
    + app('fragile', join(editFolder, 'fragile')) + app('rules', join(examples, 'shop-contexts'))
    + app('modules', join(examples, 'shop-modules'))
    // slow: a build that takes half a minute, so that a probe can cancel a full run during the build
    + `  - name: slow\n    version: 1.0.0\n    directory: ${join(examples, 'order-spring').replaceAll('\\', '/')}\n`
    + `    config: order.yaml\n    output: out/slow\n    build:\n      directory: ${editFolder.replaceAll('\\', '/')}\n`
    // node from the path: a quoted path with spaces (C:\Program Files) breaks the quoting of the shell on Windows
    + `      command: 'node -e "setTimeout(() => {}, 30000)"'\n`);
}

/** Makes the workspace of the probes of corrections a Git repository with its outputs committed, as in practice. */
function editRepository() {
  const git = (...args) => spawnSync('git', args, { cwd: editFolder, stdio: 'ignore' });
  git('init', '-q', '-b', 'main');
  git('config', 'user.name', 'Probe');
  git('config', 'user.email', 'probe@example.com');
  git('config', 'commit.gpgsign', 'false');
  writeFileSync(join(editFolder, 'notes.txt'), 'notes of the user\n');
  git('add', '-A');
  git('commit', '-q', '-m', 'workspace');
}

/** Writes the workspace of the probes of the history and records three runs: the example, the example without its
 *  read model, the example with the use case that cancels orders. */
function historyWorkspace() {
  removeTree(historyFolder);
  mkdirSync(historyFolder, { recursive: true });
  cpSync(join(examples, 'order-adapters', 'src'), join(historyFolder, 'app', 'src'), { recursive: true });
  cpSync(join(examples, 'order-adapters', 'pom.xml'), join(historyFolder, 'app', 'pom.xml'));
  const config = readFileSync(join(examples, 'order-adapters', 'dddlens.yaml'), 'utf8').replace(/\r\n/g, '\n');
  writeFileSync(join(historyFolder, 'history.yaml'), config);
  writeFileSync(join(historyFolder, 'dddlens-workspace.yaml'), 'version: 1\nsystem:\n  output: out/system\napplications:\n'
    + '  - name: history\n    version: 1.0.0\n    directory: app\n    source: sources\n    config: history.yaml\n'
    + '    output: out/history\n');
  const git = (...args) => spawnSync('git', args, { cwd: historyFolder, stdio: 'ignore' });
  git('init', '-q', '-b', 'main');
  git('config', 'user.name', 'Probe');
  git('config', 'user.email', 'probe@example.com');
  git('config', 'commit.gpgsign', 'false');
  const record = (message) => {
    const run = spawnSync('java', [LOG, '-jar', jar, 'dddlens-workspace.yaml', '--run-only'], { cwd: historyFolder, stdio: 'inherit' });
    if (run.status !== 0) {
      process.exit(run.status ?? 1);
    }
    git('add', '-A');
    git('commit', '-q', '-m', message);
  };
  record('first state');
  writeFileSync(join(historyFolder, 'history.yaml'), config.replace(
    '  - { class: application.model.OrderSummary, role: READ_MODEL, projectionOf: [domain.Order] }\n', ''));
  record('without the read model');
  cpSync(join(workspace, 'history-step', 'src'), join(historyFolder, 'app', 'src'), { recursive: true });
  record('cancel orders');
}

let server;
if (mode === 'workspace') {
  const run = spawnSync('java', [LOG, '-jar', jar, 'dddlens-workspace.yaml', '--run-only'], { cwd: workspace, stdio: 'inherit' });
  if (run.status !== 0) {
    process.exit(run.status ?? 1);
  }
  writeFileSync(probeWorkspace, readFileSync(join(workspace, 'dddlens-workspace.yaml'), 'utf8')
    + '  - name: inventory\n    version: 0.1.0\n    directory: ../inventory-missing\n    source: sources\n'
    + '    output: target/inventory\n');
  server = spawn('java', [LOG, '-jar', jar, 'e2e-workspace.yaml', '--no-browser', '--port', port], { cwd: workspace, stdio: 'inherit' });
} else if (mode === 'edit') {
  editWorkspace();
  const run = spawnSync('java', [LOG, '-jar', jar, 'dddlens-workspace.yaml', '--run-only'], { cwd: editFolder, stdio: 'inherit' });
  if (run.status !== 0) {
    process.exit(run.status ?? 1);
  }
  editRepository();
  server = spawn('java', [LOG, '-jar', jar, 'dddlens-workspace.yaml', '--no-browser', '--port', port], { cwd: editFolder, stdio: 'inherit' });
} else if (mode === 'history') {
  historyWorkspace();
  server = spawn('java', [LOG, '-jar', jar, 'dddlens-workspace.yaml', '--no-browser', '--port', port], { cwd: historyFolder, stdio: 'inherit' });
} else if (mode === 'frontend') {
  // the web shop with the two services it calls, read from their sources
  removeTree(frontendFolder);
  mkdirSync(frontendFolder, { recursive: true });
  const path = (folder) => join(examples, folder).replaceAll('\\', '/');
  const app = (name) => `  - name: ${name}\n    version: 1.0.0\n    directory: ${path(name)}\n    source: sources\n`
    + `    config: ${path(name)}/dddlens.yaml\n    output: out/${name}\n`;
  // both forms of the images, so that the probes see which one the views show
  writeFileSync(join(frontendFolder, 'dddlens-workspace.yaml'), 'version: 1\nsystem:\n  output: out/system\n'
    + '  formats: [nomnoml, plantuml, html, svg]\n  svg: { sources: [plantuml, nomnoml] }\n'
    + 'applications:\n' + app('order-adapters') + app('payment')
    + `frontends:\n  - name: shop-web\n    directory: ${path('shop-web')}\n    apis:\n`
    + `      - ${path('shop-web')}/api/orders-api.yaml\n      - ${path('shop-web')}/api/payment-api.yaml\n`
    + '    prefixes:\n'
    + '      - { prefix: /api/orders-service, application: order-adapters, rewrite: "" }\n'
    + '      - { prefix: /api/payment-service, application: payment, rewrite: "" }\n'
    + '    httpWrappers:\n      - { class: Gateway, method: send, verb: DELETE, url: 1 }\n');
  const run = spawnSync('java', [LOG, '-jar', jar, 'dddlens-workspace.yaml', '--run-only'], { cwd: frontendFolder, stdio: 'inherit' });
  if (run.status !== 0) {
    process.exit(run.status ?? 1);
  }
  server = spawn('java', [LOG, '-jar', jar, 'dddlens-workspace.yaml', '--no-browser', '--port', port], { cwd: frontendFolder, stdio: 'inherit' });
} else if (mode === 'events') {
  // the stock service that hands each change to every subscription, read from its sources with its AsyncAPI
  // description; the warehouse receives through its own queue, the audit is declared by a probe
  removeTree(eventsFolder);
  mkdirSync(eventsFolder, { recursive: true });
  const stock = join(examples, 'events-artemis-multicast').replaceAll('\\', '/');
  writeFileSync(join(eventsFolder, 'dddlens-workspace.yaml'), 'version: 1\nsystem:\n  output: out/system\n'
    + `applications:\n  - name: stock\n    version: 1.0.0\n    directory: ${stock}\n    source: sources\n`
    + `    config: ${stock}/dddlens.yaml\n    output: out/stock\n    apis:\n      - ${stock}/contracts/asyncapi.yaml\n`
    + 'externalSystems:\n  - name: warehouse\n    kind: partner\n    receives:\n'
    + '      - { contract: stock.events, subscription: warehouse }\n  - name: audit\n    kind: partner\n');
  const run = spawnSync('java', [LOG, '-jar', jar, 'dddlens-workspace.yaml', '--run-only'], { cwd: eventsFolder, stdio: 'inherit' });
  if (run.status !== 0) {
    process.exit(run.status ?? 1);
  }
  server = spawn('java', [LOG, '-jar', jar, 'dddlens-workspace.yaml', '--no-browser', '--port', port], { cwd: eventsFolder, stdio: 'inherit' });
} else if (mode === 'wizard') {
  // two copies of a Maven example the wizard adds, a documentation folder it creates; no workspace is open
  removeTree(wizardFolder);
  for (const name of ['orders', 'billing']) {
    cpSync(join(examples, 'order-adapters', 'src'), join(wizardFolder, 'projects', name, 'src'), { recursive: true });
    cpSync(join(examples, 'order-adapters', 'pom.xml'), join(wizardFolder, 'projects', name, 'pom.xml'));
  }
  server = spawn('java', [LOG, '-jar', jar, '--no-browser', '--port', port], { cwd: wizardFolder, stdio: 'inherit' });
} else {
  server = spawn('java', [LOG, '-jar', jar, '--no-browser', '--port', port], { cwd: mkdtempSync(join(tmpdir(), 'dddlens-ui-')), stdio: 'inherit' });
}
const stop = () => {
  server.kill();
  if (mode === 'edit' || mode === 'history') {
    // the repository of the probes must not stay read-only behind, or mvn clean fails
    removeTree(join(mode === 'edit' ? editFolder : historyFolder, '.git'));
  }
};
process.on('SIGTERM', stop);
process.on('SIGINT', stop);
process.on('exit', stop);
server.on('exit', (code) => process.exit(code ?? 0));
