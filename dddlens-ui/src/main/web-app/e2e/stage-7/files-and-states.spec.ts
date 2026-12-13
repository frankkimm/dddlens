import { expect, test, type Page } from '@playwright/test';

// Probe of the additions to the comparison of states: the files of an application with the model export as a tree
// and a search, the states of the code to pick from, changing the workspace and the dialog of the system. The
// workspace comes from serve.mjs workspace; the states of the code and the dialog are answered by the probe, since
// the examples are no repositories of their own and a probe cannot click in a dialog of the system.

const ORDER = 'com.example.orders.domain.Order';

function main(page: Page) {
  return page.getByRole('main');
}

test('die Dateien zeigen die Konfiguration und den Modell-Export mit Suche', async ({ page }) => {
  await page.goto('/#/app/order/files');

  await expect(main(page).getByRole('heading', { level: 1 })).toHaveText('Dateien');
  const files = main(page).getByRole('list').first();
  await expect(files.getByRole('button', { name: /Konfiguration \(dddlens.yaml\)/ })).toHaveAttribute('aria-current', 'page');
  await expect(files.getByRole('button', { name: /Workspace-Datei/ })).toBeVisible();
  await expect(main(page).locator('.yaml .key:not(:empty)').first()).toBeVisible();

  // the YAML folds like the JSON
  const lines = main(page).locator('.yaml .line');
  const all = await lines.count();
  await main(page).getByRole('button', { name: 'Alles zuklappen' }).click();
  await expect.poll(() => lines.count()).toBeLessThan(all);
  await main(page).locator('.yaml .fold[aria-expanded="false"]').first().click();
  await main(page).getByRole('button', { name: 'Alles aufklappen' }).click();
  await expect(lines).toHaveCount(all);

  await files.getByRole('button', { name: /model\.json/ }).click();
  await expect(main(page).getByRole('heading', { level: 2 })).toHaveText('model.json');
  await main(page).getByRole('searchbox', { name: 'Im JSON suchen, z. B. einen Typ' }).fill(ORDER);
  await expect(main(page).getByText(/^\d+ Treffer$/)).toBeVisible();
  await main(page).locator('.hit').first().click();
  await expect(main(page).locator('dl-json-node .marked')).toBeVisible();
  await main(page).getByRole('button', { name: 'Alles zuklappen' }).click();
  await expect(main(page).locator('dl-json-node .marked')).toHaveCount(0);
  await main(page).getByRole('button', { name: 'Alles aufklappen' }).click();
  await expect(main(page).locator('dl-json-node .toggle[aria-expanded="false"]')).toHaveCount(0);
});

test('vom Typ führt ein Knopf an seine Stelle im Modell-Export, von den Regeln zur Konfiguration', async ({ page }) => {
  await page.goto(`/#/app/order/type/${ORDER}`);
  await main(page).getByRole('link', { name: 'Im Modell-Export zeigen' }).click();

  await expect(page).toHaveURL(/files\?file=export/);
  await expect(main(page).locator('dl-json-node .marked')).toContainText(ORDER);

  await page.goto('/#/app/order/rules');
  await main(page).getByRole('link', { name: 'Datei zeigen' }).click();
  await expect(main(page).getByRole('heading', { level: 2 })).toHaveText('Konfiguration (dddlens.yaml)');
});

test('die Felder des Vergleichs bieten Commits, Branches und Tags an und prüfen das Getippte', async ({ page }) => {
  const head = { name: 'b2c3d4e5', commit: 'b2c3d4e5'.padEnd(40, '0'), time: '2026-11-09T10:00:00Z',
    subject: 'Neue Rollen für Command- und Query-API', remote: false };
  const older = { name: 'a1b2c3d4', commit: 'a1b2c3d4'.padEnd(40, '0'), time: '2026-11-06T10:00:00Z',
    subject: 'Erster Stand', remote: false };
  await page.route('**/api/query/apps/order/code-states', (route) => route.fulfill({ json: {
    branch: 'main', head, commits: [head, older],
    branches: [{ ...head, name: 'main' }, { ...older, name: 'origin/feature/rollen', remote: true }],
    tags: [{ ...older, name: 'v1.0' }],
  } }));
  await page.route('**/api/query/apps/order/code-states/check?**', (route) => {
    const state = new URL(route.request().url()).searchParams.get('state');
    return route.fulfill({ json: state === 'HEAD~1'
      ? { state, found: older, problem: null }
      : { state, found: null, problem: `Unknown state '${state}'` } });
  });
  await page.goto('/#/app/order/compare-states');

  const from = main(page).getByRole('combobox', { name: 'Älterer Stand (Branch, Tag oder Commit)' });
  const to = main(page).getByRole('combobox', { name: 'Neuerer Stand' });
  await expect(to).toHaveAttribute('placeholder', 'leer: main (ausgecheckt)');
  await from.click();
  const list = main(page).getByRole('listbox');
  await expect(list.getByRole('group', { name: 'Commits' })).toBeVisible();
  await expect(list.getByRole('group', { name: 'Branches' })).toContainText('Server');
  await expect(list.getByRole('group', { name: 'Tags' })).toContainText('v1.0');

  await from.fill('Rollen');
  // the commit, main at the same commit and the branch with the word in its name
  await expect(list.getByRole('option')).toHaveCount(3);
  await from.press('ArrowDown');
  await from.press('Enter');
  await expect(from).toHaveValue('b2c3d4e5');
  await expect(main(page).getByText('Neue Rollen für Command- und Query-API')).toBeVisible();

  await from.fill('HEAD~1');
  await expect(main(page).getByText('Erster Stand')).toBeVisible();
  await from.fill('gibt-es-nicht');
  await expect(main(page).getByText("Unknown state 'gibt-es-nicht'")).toBeVisible();
  await expect(from).toHaveAttribute('aria-invalid', 'true');
  await expect(main(page).getByText('Weitere Optionen')).toBeVisible();
  // the same comparison as a command of the command line
  await expect(main(page).locator('dl-cli-command code')).toContainText(/^dddlens diff --workspace .+ --code order --from gibt-es-nicht --source sources$/);
  await expect(main(page).locator('dl-cli-command').getByRole('button', { name: 'Kopieren' })).toBeVisible();
});

test('die Kopfleiste führt zum Wechsel des Workspace; der Dialog des Systems füllt den Pfad', async ({ page }) => {
  await page.route('**/api/query/path-dialog', (route) => route.fulfill({ json: { available: true } }));
  await page.route('**/api/command/path-dialog', (route) => route.fulfill({ json: { path: 'C:/work/other/dddlens-workspace.yaml' } }));
  await page.goto('/#/system');

  await page.getByRole('banner').getByRole('link', { name: 'Workspace wechseln …' }).click();
  await expect(main(page).getByRole('heading', { level: 1 })).toHaveText('Workspace wechseln');
  await main(page).getByRole('button', { name: 'Durchsuchen …: Workspace-Datei' }).click();
  await expect(main(page).getByRole('textbox', { name: 'Workspace-Datei' })).toHaveValue('C:/work/other/dddlens-workspace.yaml');

  await main(page).getByRole('link', { name: 'beim offenen bleiben' }).click();
  await expect(page).toHaveURL(/#\/system/);
});

test('ohne Bildschirm am Server fehlt der Knopf für den Dialog', async ({ page }) => {
  await page.route('**/api/query/path-dialog', (route) => route.fulfill({ json: { available: false } }));
  await page.goto('/#/?change=1');

  await expect(main(page).getByRole('textbox', { name: 'Workspace-Datei' })).toBeVisible();
  await expect(main(page).getByRole('button', { name: /Durchsuchen/ })).toHaveCount(0);
});

test('ein laufender Vergleich zeigt seine Schritte und erscheint beim Wiederkommen', async ({ page }) => {
  const started = new Date(Date.now() - 65_000).toISOString();
  await page.route('**/api/query/code-comparisons/current', (route) => route.fulfill({ json: {
    id: 'c1', application: 'order', from: 'main', to: null, running: true, step: 'order @ a1b2c3d4e5f6', line: null,
    result: null, problem: null, fromState: null, toState: null, same: false, startedAt: started, finishedAt: null,
    comparing: false, lines: ['[INFO] Compiling 12 source files'],
    states: [
      { label: 'order @ a1b2c3d4e5f6', step: 'done', built: false, reused: true },
      { label: 'order @ b2c3d4e5f6a7', step: 'analysis', built: false, reused: false },
    ],
  } }));
  await page.route('**/api/command/code-comparisons', (route) => route.fulfill({ status: 409,
    contentType: 'application/problem+json', json: { code: 'CONFLICT', status: 409, detail: 'A comparison is going on; wait for it.' } }));
  await page.goto('/#/app/order/compare-states');

  const progress = main(page).getByRole('region', { name: 'Der Vergleich läuft …' });
  await expect(progress).toContainText('order @ b2c3d4e5f6a7');
  await expect(progress).toContainText('Ausgaben eines früheren Vergleichs übernommen');
  await expect(progress.locator('li.running')).toContainText('Analyse');
  await expect(progress).toContainText(/seit 1 min \d+ s/);
  await expect(progress).toContainText('Compiling 12 source files');
  await expect(main(page).getByRole('combobox', { name: 'Älterer Stand (Branch, Tag oder Commit)' })).toHaveValue('main');
  await expect(main(page).getByRole('button', { name: 'Vergleich starten' })).toBeDisabled();
});

test('ein zweiter Vergleich wird auf Deutsch abgelehnt', async ({ page }) => {
  await page.route('**/api/command/code-comparisons', (route) => route.fulfill({ status: 409,
    contentType: 'application/problem+json', json: { code: 'CONFLICT', status: 409, detail: 'A comparison is going on; wait for it.' } }));
  await page.goto('/#/app/order/compare-states');

  await main(page).getByRole('combobox', { name: 'Älterer Stand (Branch, Tag oder Commit)' }).fill('main');
  await main(page).getByRole('button', { name: 'Vergleich starten' }).click();
  await expect(main(page).getByText('Es läuft schon ein Vergleich; warte, bis er fertig ist.')).toBeVisible();
});

test('die Einstellungen zeigen den Ordner der Kopien und schreiben einen gewählten in die Workspace-Datei', async ({ page }) => {
  await page.route('**/api/query/path-dialog', (route) => route.fulfill({ json: { available: true } }));
  await page.route('**/api/command/path-dialog', (route) => route.fulfill({ json: { path: 'D:/kopien' } }));
  let sent: unknown;
  await page.route('**/api/command/settings', async (route) => {
    sent = route.request().postDataJSON();
    const current = await (await page.request.get('/api/query/settings')).json();
    await route.fulfill({ json: { ...current, checkouts: 'D:/kopien', checkoutsSet: true } });
  });
  await page.goto('/#/settings');

  const field = main(page).getByRole('textbox', { name: /Ordner der Kopien/ });
  await expect(field).toHaveValue(/repositories$/);
  await main(page).getByRole('button', { name: 'Durchsuchen …: Ordner der Kopien' }).click();
  await expect(field).toHaveValue('D:/kopien');
  await main(page).getByRole('button', { name: 'Ordner übernehmen' }).click();
  await expect(main(page).getByText(/Ordner in die Workspace-Datei geschrieben/)).toBeVisible();
  expect(sent).toMatchObject({ checkouts: 'D:/kopien' });
  await expect(main(page).locator('dl-cli-command code').last()).toContainText(/dddlens clean --workspace .+ --all$/);
});

test('der Bericht eines Laufs steht formatiert unter den Dateien und lässt sich durchsuchen', async ({ page }) => {
  await page.goto('/#/app/order/files?file=report');

  await expect(main(page).locator('.viewer-head h2')).toHaveText(/\.md$/);
  await expect(main(page).locator('dl-markdown table').first()).toBeVisible();
  await main(page).getByRole('searchbox').fill('order');
  await expect(main(page).getByText(/^\d+ Treffer$/)).toBeVisible();
  await main(page).locator('.hit').first().click();
  await expect(main(page).locator('dl-markdown .marked')).toBeVisible();
});

test('die Einstellungen nennen die Datei dieses Rechners und nehmen das Graphviz-Programm', async ({ page }) => {
  await page.route('**/api/query/path-dialog', (route) => route.fulfill({ json: { available: true } }));
  await page.route('**/api/command/path-dialog', (route) => route.fulfill({ json: { path: 'C:/Graphviz/bin/dot.exe' } }));
  let sent: unknown;
  await page.route('**/api/command/settings', async (route) => {
    sent = route.request().postDataJSON();
    const current = await (await page.request.get('/api/query/settings')).json();
    await route.fulfill({ json: { ...current, graphvizDot: 'C:/Graphviz/bin/dot.exe', graphvizUsed: 'C:/Graphviz/bin/dot.exe' } });
  });
  await page.goto('/#/settings');

  const machine = main(page).getByRole('region', { name: 'Dieser Rechner', exact: true });
  await expect(machine).toContainText('settings.yaml');
  await expect(machine).toContainText('Gilt für alle Workspaces auf diesem Rechner');
  await machine.getByRole('button', { name: 'Durchsuchen …: Graphviz-Programm (dot)' }).click();
  await expect(machine.getByRole('textbox', { name: /Graphviz-Programm/ })).toHaveValue('C:/Graphviz/bin/dot.exe');
  await machine.getByRole('button', { name: 'Pfad übernehmen', exact: true }).click();
  await expect(machine.getByText('Gespeichert; gilt ab dem nächsten Bild.')).toBeVisible();
  expect(sent).toMatchObject({ graphvizDot: 'C:/Graphviz/bin/dot.exe' });
});
