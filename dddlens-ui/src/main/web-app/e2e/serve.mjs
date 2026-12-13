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
//   node serve.mjs processes <port>  runs five applications with BPMN models in target/e2e-processes and serves it,
//                                    for the probes of processes
//   node serve.mjs deployment <port> runs two services delivered by Argo CD definitions and Helm charts from Git
//                                    repositories in target/e2e-deployment and serves it, for the probes of operations
//   node serve.mjs deployment-missing <port>
//                                    the same workspace in target/e2e-deployment-missing, but the module for
//                                    deliveries cannot be resolved (a Maven repository of its own without it): the
//                                    UI starts all the same and explains it
//   node serve.mjs deployment-many <port>
//                                    one service delivered by Helm charts into eleven environments (dev-a … dev-f,
//                                    test-1 … test-3, prod-eu, prod-us) in target/e2e-deployment-many: the tables of
//                                    the environments are turned and grouped
//   node serve.mjs empty <port>      serves the UI without a workspace (start page)
// The jar comes from DDDLENS_UI_JAR or dddlens-ui/target, the examples from DDDLENS_EXAMPLES or dddlens-examples.
import { spawn, spawnSync } from 'node:child_process';
import { chmodSync, cpSync, existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { homedir, tmpdir } from 'node:os';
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
// the probes of the operations view keep their own central folder, so that clearing caches or writing start scripts
// never touches the one of the user
export const homeFolder = join(target, 'e2e-home');
const HOME = `-Ddddlens.home=${homeFolder}`;

export const editFolder = join(target, 'e2e-edit');

/** The workspace of the probes of the history. */
export const historyFolder = join(target, 'e2e-history');

/** The folder of the probes of the wizard: projects to add and the documentation folder it creates. */
export const wizardFolder = join(target, 'e2e-wizard');

/** The folder of the probes of frontends: the workspace of the web shop and the services it calls. */
export const frontendFolder = join(target, 'e2e-frontend');

/** The folder of the probes of events: the workspace of the stock service with its contract. */
export const eventsFolder = join(target, 'e2e-events');

/** The folder of the probes of processes: five applications with their BPMN models. */
export const processesFolder = join(target, 'e2e-processes');
/** The folder of the probes of operations: Git repositories of deliveries, their workspace and a Maven repository. */
export const deploymentFolder = join(target, 'e2e-deployment');

/** The folder of the probe of operations without the module for deliveries. */
export const deploymentMissingFolder = join(target, 'e2e-deployment-missing');

/** The folder of the probe of operations with many environments. */
export const deploymentManyFolder = join(target, 'e2e-deployment-many');

/** The fixtures of deliveries shared with the acceptance tests. */
const deploymentFixtures = resolve(here, '../../../../../dddlens-acceptance-tests/src/test/resources/deployment');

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

/** Builds a bare Git repository from a folder with one subfolder per branch and an optional tags.txt, like the
 *  fixtures of the acceptance tests: each branch an orphan commit, main the default branch. */
function gitRepository(source, repository) {
  removeTree(repository);
  const work = `${repository}.work`;
  removeTree(work);
  mkdirSync(repository, { recursive: true });
  mkdirSync(work, { recursive: true });
  const branches = readdirSync(source, { withFileTypes: true }).filter((entry) => entry.isDirectory())
    .map((entry) => entry.name).sort();
  const first = branches.includes('main') ? 'main' : branches[0];
  const git = (cwd, ...args) => {
    const result = spawnSync('git', args, { cwd, stdio: 'ignore' });
    if (result.status !== 0) {
      throw new Error(`git ${args.join(' ')} failed in ${cwd}`);
    }
  };
  git(repository, 'init', '--quiet', '--bare', `--initial-branch=${first}`);
  git(work, 'init', '--quiet', `--initial-branch=${first}`);
  for (const branch of branches) {
    git(work, 'checkout', '--quiet', '--orphan', branch);
    git(work, 'rm', '-rf', '--quiet', '--ignore-unmatch', '.');
    cpSync(join(source, branch), work, { recursive: true });
    git(work, 'add', '--all');
    git(work, '-c', 'user.name=dddlens', '-c', 'user.email=dddlens@example.com', '-c', 'commit.gpgsign=false',
      'commit', '--quiet', '--allow-empty', '-m', `state ${branch}`);
    git(work, 'push', '--quiet', repository, `${branch}:refs/heads/${branch}`);
  }
  const tags = join(source, 'tags.txt');
  if (existsSync(tags)) {
    for (const line of readFileSync(tags, 'utf8').split(/\r?\n/)) {
      const parts = line.trim().split(/\s+/);
      if (parts.length === 2) {
        git(repository, 'tag', parts[0], parts[1]);
      }
    }
  }
  removeTree(work);
}

/** Writes the workspace of the probes of operations: two applications from their sources, delivered by Argo CD
 *  definitions from a Git repository with Helm charts from another, and a catalogue. */
function deploymentWorkspace(folder = deploymentFolder) {
  removeTree(folder);
  mkdirSync(folder, { recursive: true });
  const repositories = join(folder, 'repositories');
  for (const name of ['charts', 'shop-deploy']) {
    gitRepository(join(deploymentFixtures, 'repositories', name), join(repositories, `${name}.git`));
  }
  const path = (folder) => join(examples, folder).replaceAll('\\', '/');
  const app = (name, folder) => `  - name: ${name}\n    version: 1.0.0\n    directory: ${path(folder)}\n`
    + `    source: sources\n    config: ${path(folder)}/dddlens.yaml\n    output: out/${name}\n`;
  // shipping deploys a model of its own (a copy of events-config with the shipping process and a class that deploys
  // it), so that the page of a deployed process names the environments its application is delivered to
  const shipping = join(folder, 'shipping-src');
  cpSync(join(examples, 'events-config'), shipping, { recursive: true, filter: (source) => !/[\\/]target$/.test(source) });
  mkdirSync(join(shipping, 'src', 'main', 'resources', 'processes'), { recursive: true });
  cpSync(join(examples, 'process-annotation', 'src', 'main', 'resources', 'processes', 'shipping.bpmn'),
    join(shipping, 'src', 'main', 'resources', 'processes', 'shipping.bpmn'));
  writeFileSync(join(shipping, 'src', 'main', 'java', 'com', 'example', 'events', 'config', 'ShippingProcesses.java'),
    'package com.example.events.config;\n\nimport io.camunda.client.annotation.Deployment;\n\n'
    + '@Deployment(resources = "classpath*:/processes/*.bpmn")\npublic class ShippingProcesses {\n}\n');
  // events-config does not depend on the Camunda client: the annotation comes as a source of its own, as the client
  // declares it
  const annotation = join(shipping, 'src', 'main', 'java', 'io', 'camunda', 'client', 'annotation');
  mkdirSync(annotation, { recursive: true });
  writeFileSync(join(annotation, 'Deployment.java'), 'package io.camunda.client.annotation;\n\n'
    + 'import java.lang.annotation.Retention;\nimport java.lang.annotation.RetentionPolicy;\n\n'
    + '@Retention(RetentionPolicy.RUNTIME)\npublic @interface Deployment {\n  String[] resources() default {};\n}\n');
  // a repository of its own with an address on a Git host, so that the properties link into its sources at the commit
  const shippingGit = (...args) => spawnSync('git', args, { cwd: shipping, stdio: 'ignore' });
  shippingGit('init', '-q', '-b', 'main');
  shippingGit('config', 'user.name', 'Probe');
  shippingGit('config', 'user.email', 'probe@example.com');
  shippingGit('config', 'commit.gpgsign', 'false');
  shippingGit('add', '-A');
  shippingGit('commit', '-q', '-m', 'shipping');
  shippingGit('remote', 'add', 'origin', 'https://github.com/example/shipping.git');
  const shippingApp = `  - name: shipping\n    version: 1.0.0\n    directory: ${shipping.replaceAll('\\', '/')}\n`
    + `    source: sources\n    config: ${path('events-config')}/dddlens.yaml\n    output: out/shipping\n`;
  const fixtures = deploymentFixtures.replaceAll('\\', '/');
  writeFileSync(join(folder, 'dddlens-workspace.yaml'), 'version: 1\nsystem:\n  output: out/system\n'
    // the process of order comes from a further source, so that the operations show it in the environments
    + 'applications:\n' + app('order', 'order-adapters')
    + `    processes:\n      - ${path('process-collaboration/src/main/resources/processes')}\n`
    + app('payment', 'payment') + shippingApp
    + `deployments:\n  sources:\n    - repository: ${repositories.replaceAll('\\', '/')}/shop-deploy.git\n`
    + '      paths: [apps/]\n  repositories:\n    - from: https://git.example.com/shop/\n'
    + `      to: ${repositories.replaceAll('\\', '/')}/\n`
    + '  environments:\n    pattern: "shop-(?<stage>.+)"\n    from: namespace\n'
    // the dependency of shipping stays missing: the probes stay offline
    + '  buildDependencies: false\n'
    + `catalogs:\n  - ${fixtures}/catalog/all.yaml\n  - ${fixtures}/catalog/components.yaml\n`);
}

/** The arguments that let the UI load the module for deliveries on demand from a Maven repository of the probes:
 *  the module built in the reactor and its parent are installed there, everything else comes read-only from the
 *  local repository of the user, which stays untouched. */
function deploymentRepository(folder = deploymentFolder) {
  const repository = join(folder, 'repository');
  const module = resolve(here, '../../../../../dddlens-deployment');
  const built = readdirSync(join(module, 'target')).find((name) => /^dddlens-deployment-[\d.]+(-SNAPSHOT)?\.jar$/.test(name));
  if (!built) {
    throw new Error('dddlens-deployment is not built; run mvn package for it first');
  }
  const mvn = (...args) => {
    const result = spawnSync('mvn', ['-B', '-q', '-ntp', ...args], { stdio: 'inherit', shell: process.platform === 'win32' });
    if (result.status !== 0) {
      throw new Error(`mvn ${args.join(' ')} failed`);
    }
  };
  const install = 'org.apache.maven.plugins:maven-install-plugin:3.1.3:install-file';
  mvn(install, `-Dfile=${resolve(module, '../pom.xml')}`, `-DpomFile=${resolve(module, '../pom.xml')}`,
    `-DlocalRepositoryPath=${repository}`);
  mvn(install, `-Dfile=${join(module, 'target', built)}`, `-DpomFile=${join(module, 'pom.xml')}`,
    `-DlocalRepositoryPath=${repository}`);
  return [`-Dmaven.repo.local=${repository}`, `-Dmaven.repo.local.tail=${join(homedir(), '.m2', 'repository')}`];
}

/** Writes the workspace of the probe with many environments: the chart of order from its state main in the
 *  environments dev-a … dev-f and test-1 … test-3, from the state release-1 in prod-eu and prod-us; the namespaces
 *  name the environments. */
function deploymentManyWorkspace() {
  removeTree(deploymentManyFolder);
  mkdirSync(deploymentManyFolder, { recursive: true });
  const repositories = join(deploymentManyFolder, 'repositories');
  gitRepository(join(deploymentFixtures, 'repositories', 'charts'), join(repositories, 'charts.git'));
  const path = (folder) => join(examples, folder).replaceAll('\\', '/');
  const environments = (names) => names.map((name) => `            - name: ${name}\n              namespace: ${name}\n`).join('');
  const charts = repositories.replaceAll('\\', '/') + '/charts.git';
  writeFileSync(join(deploymentManyFolder, 'dddlens-workspace.yaml'), 'version: 1\nsystem:\n  output: out/system\n'
    + 'applications:\n  - name: order\n    version: 1.0.0\n'
    + `    directory: ${path('order-adapters')}\n    source: sources\n    config: ${path('order-adapters')}/dddlens.yaml\n`
    + '    output: out/order\n'
    + `    processes:\n      - ${path('process-collaboration/src/main/resources/processes')}\n`
    + '    deployment:\n      charts: [charts/order]\n'
    + `deployments:\n  sources:\n    - repository: ${charts}\n      ref: main\n      charts:\n        - path: charts/order\n`
    + '          environments:\n'
    + environments(['dev-a', 'dev-b', 'dev-c', 'dev-d', 'dev-e', 'dev-f', 'test-1', 'test-2', 'test-3'])
    + `    - repository: ${charts}\n      ref: release-1\n      charts:\n        - path: charts/order\n`
    + '          environments:\n' + environments(['prod-eu', 'prod-us'])
    + '  buildDependencies: false\n');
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
} else if (mode === 'processes') {
  // shipping carries a drawing (BPMNDI), invoicing binds its steps through use cases to a port and its adapter,
  // ordering starts the payment process of payments, returns has a second version of its model in a folder of its own
  removeTree(processesFolder);
  mkdirSync(processesFolder, { recursive: true });
  const path = (folder) => join(examples, folder).replaceAll('\\', '/');
  // payments works on a copy of its configuration, which the probe of “Assign a channel …” writes to
  cpSync(join(examples, 'process-messages', 'dddlens.yaml'), join(processesFolder, 'payments.yaml'));
  const app = (name, folder, extra = '', config = `${path(folder)}/dddlens.yaml`) => `  - name: ${name}\n    version: 1.0.0\n    directory: ${path(folder)}\n`
    + `    source: sources\n    config: ${config}\n    output: out/${name}\n` + extra;
  writeFileSync(join(processesFolder, 'dddlens-workspace.yaml'), 'version: 1\nsystem:\n  output: out/system\n'
    + 'applications:\n' + app('shipping', 'process-annotation') + app('invoicing', 'process-client') + app('ordering', 'process-collaboration')
    + app('payments', 'process-messages', '', 'payments.yaml')
    + app('returns', 'process-versions', `    processes:\n      - ${path('process-versions')}/models\n`)
    // the step Book invoice of invoicing books at the ledger, a partner system its REST client calls
    + 'externalSystems:\n  - { name: ledger, kind: partner }\nrelations:\n  - { from: invoicing, client: LedgerClient, to: ledger }\n');
  const run = spawnSync('java', [LOG, '-jar', jar, 'dddlens-workspace.yaml', '--run-only'], { cwd: processesFolder, stdio: 'inherit' });
  if (run.status !== 0) {
    process.exit(run.status ?? 1);
  }
  server = spawn('java', [LOG, '-jar', jar, 'dddlens-workspace.yaml', '--no-browser', '--port', port], { cwd: processesFolder, stdio: 'inherit' });
} else if (mode === 'deployment') {
  deploymentWorkspace();
  const run = spawnSync('java', [LOG, HOME, ...deploymentRepository(), '-jar', jar, 'dddlens-workspace.yaml', '--run-only'],
    { cwd: deploymentFolder, stdio: 'inherit' });
  if (run.status !== 0) {
    process.exit(run.status ?? 1);
  }
  server = spawn('java', [LOG, HOME, ...deploymentRepository(), '-jar', jar, 'dddlens-workspace.yaml', '--no-browser',
    '--port', port], { cwd: deploymentFolder, stdio: 'inherit' });
} else if (mode === 'deployment-many') {
  deploymentManyWorkspace();
  const repository = deploymentRepository(deploymentManyFolder);
  const run = spawnSync('java', [LOG, ...repository, '-jar', jar, 'dddlens-workspace.yaml', '--run-only'],
    { cwd: deploymentManyFolder, stdio: 'inherit' });
  if (run.status !== 0) {
    process.exit(run.status ?? 1);
  }
  server = spawn('java', [LOG, ...repository, '-jar', jar, 'dddlens-workspace.yaml', '--no-browser', '--port', port],
    { cwd: deploymentManyFolder, stdio: 'inherit' });
} else if (mode === 'deployment-missing') {
  // a Maven repository of its own without the module for deliveries and without the repository of the user as a
  // fallback: a release build installs the module there, so it would be found. The examples are read from their
  // sources and need no dependencies. The module cannot be resolved, as in a container without network access; the run
  // reports it as a finding and therefore ends with an error status, which is expected here
  deploymentWorkspace(deploymentMissingFolder);
  const missing = [`-Dmaven.repo.local=${join(deploymentMissingFolder, 'repository')}`];
  spawnSync('java', [LOG, ...missing, '-jar', jar, 'dddlens-workspace.yaml', '--run-only'],
    { cwd: deploymentMissingFolder, stdio: 'inherit' });
  server = spawn('java', [LOG, ...missing, '-jar', jar, 'dddlens-workspace.yaml', '--no-browser', '--port', port],
    { cwd: deploymentMissingFolder, stdio: 'inherit' });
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
