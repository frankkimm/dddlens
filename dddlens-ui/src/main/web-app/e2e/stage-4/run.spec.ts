import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { execFileSync } from 'node:child_process';
import { appendFileSync } from 'node:fs';
import path from 'node:path';

// Probe of stage 4 (ui-konzept, section 10): full run with progress, recording as one commit with the files of the
// workspace only, cancelling, a second run rejected, recording switched off, open changes. The workspace of the
// probes of corrections is a Git repository (serve.mjs edit).

test.use({ baseURL: 'http://127.0.0.1:8697' });
test.describe.configure({ mode: 'serial' });

const EDIT = path.resolve(__dirname, '../../../../../target/e2e-edit');

function git(...args: string[]): string {
  return execFileSync('git', args, { cwd: EDIT, encoding: 'utf8' });
}

function main(page: Page) {
  return page.getByRole('main');
}

function panel(page: Page) {
  return page.getByRole('dialog');
}

async function openRunPanel(page: Page) {
  await page.goto('/#/system');
  await page.getByRole('banner').getByRole('button', { name: /^Voller Lauf/ }).click();
  await expect(panel(page).getByRole('heading', { name: 'Voller Lauf' })).toBeVisible();
  // the panel shows either the form or the last run; wait for one of them, since isVisible() does not wait
  const again = panel(page).getByRole('button', { name: 'Neuer Lauf …' });
  await expect(panel(page).getByRole('button', { name: 'Lauf starten' }).or(again)).toBeVisible();
  if (await again.isVisible()) {
    await again.click();
  }
}

async function only(page: Page, application: string) {
  const boxes = panel(page).getByRole('group', { name: 'Anwendungen' }).getByRole('checkbox');
  await expect(boxes.first()).toBeVisible();
  for (const box of await boxes.all()) {
    const label = (await box.locator('xpath=..').innerText()).trim();
    await box.setChecked(label === application);
  }
}

test('ein voller Lauf zeigt seinen Fortschritt und hält genau die Dateien des Workspace als einen Commit fest', async ({ page }) => {
  appendFileSync(path.join(EDIT, 'notes.txt'), 'a change of the user\n');
  const before = git('rev-list', '--count', 'HEAD').trim();
  await openRunPanel(page);
  await only(page, 'order');
  await expect(panel(page).getByLabel('Stand danach als Commit festhalten')).toBeChecked();
  await panel(page).getByLabel('Text für den Commit (optional)').fill('Probe der Stufe 4');
  await panel(page).getByRole('button', { name: 'Lauf starten' }).click();

  await expect(panel(page)).toContainText('order', { timeout: 10_000 });
  await expect(panel(page)).toContainText('Festgehalten als Commit', { timeout: 120_000 });
  expect(git('rev-list', '--count', 'HEAD').trim()).toBe(String(Number(before) + 1));
  expect(git('log', '-1', '--format=%B')).toContain('Probe der Stufe 4');
  expect(git('log', '-1', '--format=%B')).toContain('dddlens: order @');
  const files = git('show', '--name-only', '--format=', 'HEAD').trim().split('\n');
  expect(files.every((file) => file.startsWith('out/order/') || ['dddlens-run.json', 'index.html', 'order.yaml'].includes(file)),
    files.join(', ')).toBe(true);
  expect(git('status', '--porcelain', 'notes.txt')).toContain('M notes.txt');
});

test('ein Lauf lässt sich während des Builds abbrechen; ein zweiter wird abgelehnt; nichts wird festgehalten', async ({ page }) => {
  const head = git('rev-parse', 'HEAD').trim();
  await openRunPanel(page);
  await only(page, 'slow');
  await panel(page).getByRole('button', { name: 'Lauf starten' }).click();
  await expect(panel(page)).toContainText('Build', { timeout: 30_000 });

  const session = await page.request.get('/api/session');
  const key = (await session.json()).key as string;
  const second = await page.request.post('/api/command/runs', { data: { applications: ['order'] },
    headers: { 'X-Dddlens-Key': key, Origin: 'http://127.0.0.1:8697' } });
  expect(second.status()).toBe(409);

  await panel(page).getByRole('button', { name: 'Abbrechen' }).click();
  await expect(panel(page)).toContainText('abgebrochen', { timeout: 30_000 });
  expect(git('rev-parse', 'HEAD').trim()).toBe(head);
});

test('ohne Festhalten läuft der Lauf ohne Commit, danach hält „Stand festhalten“ ihn fest', async ({ page }) => {
  await page.goto('/#/settings');
  const recording = page.getByLabel('Volle Läufe als Commit festhalten');
  await expect(recording).toBeChecked();
  await recording.uncheck();
  await page.getByRole('main').getByRole('button', { name: 'Speichern' }).click();
  await expect(page.getByRole('main')).toContainText('Gespeichert in der Workspace-Datei.');
  expect(git('diff', 'dddlens-workspace.yaml')).toContain('+  recording: false');
  git('commit', '-q', '-m', 'settings', 'dddlens-workspace.yaml');

  const head = git('rev-parse', 'HEAD').trim();
  await openRunPanel(page);
  await only(page, 'shop');
  await expect(panel(page).getByLabel('Stand danach als Commit festhalten')).not.toBeChecked();
  await panel(page).getByRole('button', { name: 'Lauf starten' }).click();
  await expect(panel(page)).toContainText('Der Lauf ist fertig.', { timeout: 120_000 });
  expect(git('rev-parse', 'HEAD').trim()).toBe(head);

  await panel(page).getByRole('button', { name: 'Stand festhalten' }).click();
  await expect(panel(page)).toContainText('Festgehalten als Commit', { timeout: 30_000 });
  expect(git('log', '-1', '--format=%s')).toContain('dddlens: shop @');
});

test('offene Änderungen zeigen den Diff zum letzten Commit und lassen sich verwerfen', async ({ page }) => {
  appendFileSync(path.join(EDIT, 'markers.yaml'), '# open change\n');
  git('add', '-N', 'markers.yaml');
  // changed outside the views: the system overview and the application show it
  await page.goto('/#/system');
  // the card of the application, not its box in the drawing of the system; after the run and the commit of the test
  // before, the server assembles the views anew, which takes longer than the default wait on a busy machine
  await expect(page.getByRole('main').locator('a.appcard', { hasText: 'markers' }))
    .toContainText('offene Änderungen', { timeout: 30_000 });
  await page.goto('/#/app/markers');
  await expect(page.getByRole('main')).toContainText('Die Konfiguration weicht vom letzten Commit', { timeout: 30_000 });
  await page.getByRole('main').locator('h1').getByRole('link', { name: 'offene Änderungen' }).click();

  await expect(page.getByRole('main').locator('.diff .added')).toContainText('# open change');
  await page.getByRole('button', { name: 'Verwerfen …' }).click();
  await page.getByRole('button', { name: 'Verwerfen', exact: true }).click();
  await expect(page.getByRole('main')).toContainText('Keine offenen Änderungen', { timeout: 15_000 });
  expect(git('status', '--porcelain', 'markers.yaml').trim()).toBe('');
  await page.goto('/#/app/markers');
  await expect(page.getByRole('main').locator('h1')).not.toContainText('offene Änderungen');
});

test('offene Änderungen lassen sich ohne Lauf committen, nur die eine Datei', async ({ page }) => {
  appendFileSync(path.join(EDIT, 'markers.yaml'), '# change to commit\n');
  appendFileSync(path.join(EDIT, 'notes.txt'), 'another change of the user\n');
  const before = git('rev-list', '--count', 'HEAD').trim();
  await page.goto('/#/app/markers/changes');
  await expect(page.getByRole('main').locator('.diff .added')).toContainText('# change to commit');

  await page.getByRole('button', { name: 'Committen …' }).click();
  await page.getByLabel('Text für den Commit (optional)').fill('Regel für markers angepasst');
  await page.getByRole('button', { name: 'Committen', exact: true }).click();
  await expect(page.getByRole('main')).toContainText('Committet', { timeout: 15_000 });
  await expect(page.getByRole('main')).toContainText('Keine offenen Änderungen');
  expect(git('rev-list', '--count', 'HEAD').trim()).toBe(String(Number(before) + 1));
  expect(git('log', '-1', '--format=%s').trim()).toBe('Regel für markers angepasst');
  expect(git('show', '--name-only', '--format=', 'HEAD').trim()).toBe('markers.yaml');
  expect(git('status', '--porcelain', 'notes.txt')).toContain('M notes.txt');
});

test('ein Lauf ohne Build zeigt den Build als übersprungen und alle übrigen Schritte abgehakt', async ({ page }) => {
  await openRunPanel(page);
  await only(page, 'order');
  await panel(page).getByLabel('ohne Build (vorhandene Klassen nehmen)').check();
  await expect(panel(page)).toContainText('Kein Build: Genommen werden die Klassen, wie sie liegen');
  await panel(page).getByRole('button', { name: 'Lauf starten' }).click();

  await expect(panel(page)).toContainText('Der Lauf ist fertig.', { timeout: 120_000 });
  const phases = panel(page).locator('.phases li');
  // each step shows its time beside its name
  await expect(phases).toHaveText([/^–Build: übersprungen$/, /^✓Auflösung([\d\w ]+ s)?: erledigt$/, /^✓Analyse([\d\w ]+ s)?: erledigt$/,
    /^✓Ausgabe([\d\w ]+ s)?: erledigt$/]);
  await expect(panel(page).getByRole('link', { name: 'Build-Protokoll' })).toHaveCount(0);
  // without build only the classes count, even where the workspace file says sources
  await expect(panel(page)).toContainText('aus Klassen');

  // the run has an address of its own, with the same steps
  await panel(page).getByRole('link', { name: 'Lauf als eigene Seite öffnen' }).click();
  await expect(page).toHaveURL(/#\/runs\/[0-9a-f-]+$/);
  await expect(main(page).getByRole('heading', { name: 'Voller Lauf', level: 1 })).toBeVisible();
  await expect(main(page)).toContainText('ohne Build');
  await expect(main(page).locator('.phases li')).toHaveText([/^–Build: übersprungen$/, /^✓Auflösung([\d\w ]+ s)?: erledigt$/, /^✓Analyse([\d\w ]+ s)?: erledigt$/,
    /^✓Ausgabe([\d\w ]+ s)?: erledigt$/]);
  await page.reload();
  await expect(main(page).locator('.phases li').first()).toHaveText('–Build: übersprungen');
  await page.goto('/#/runs/no-such-run');
  await expect(main(page)).toContainText('Diesen Lauf kennt der Server nicht mehr');
});

test('ein Lauf aus dem Quelltext zeigt bei der Anwendung, dass die Quellen gelesen wurden', async ({ page }) => {
  await openRunPanel(page);
  await only(page, 'order');
  await panel(page).getByLabel('aus dem Quelltext (ohne Build)').check();
  await expect(panel(page)).toContainText('dddlens übersetzt die Quellen der Projektordner selbst');
  await panel(page).getByRole('button', { name: 'Lauf starten' }).click();

  await expect(panel(page)).toContainText('Der Lauf ist fertig.', { timeout: 120_000 });
  await expect(panel(page).locator('.phases li').first()).toHaveText('–Build: übersprungen');
  await expect(panel(page)).toContainText('aus dem Quelltext');
  await panel(page).getByRole('link', { name: 'Lauf als eigene Seite öffnen' }).click();
  await expect(main(page)).toContainText('aus dem Quelltext');
});

test('nach einem Build führt ein Link zum Build-Protokoll', async ({ page }) => {
  test.setTimeout(180_000);
  await openRunPanel(page);
  await only(page, 'slow');
  await panel(page).getByLabel('Stand danach als Commit festhalten').uncheck();
  await panel(page).getByRole('button', { name: 'Lauf starten' }).click();
  await expect(panel(page).locator('.phases li.active')).toContainText('Build', { timeout: 30_000 });

  const log = panel(page).getByRole('link', { name: 'Build-Protokoll' });
  await expect(log).toBeVisible({ timeout: 120_000 });
  await expect(panel(page).locator('.phases li').first()).toHaveText(/^✓Build[\d\w ]+ s: erledigt$/);
  const answer = await page.request.get(await log.getAttribute('href') ?? '');
  expect(answer.status()).toBe(200);
  expect(answer.headers()['content-type']).toContain('text/plain');
});

for (const scheme of ['light', 'dark'] as const) {
  test(`Lauf, Einstellungen und offene Änderungen sind barrierefrei (${scheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    const axe = () => new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze();
    const violations = (result: Awaited<ReturnType<typeof axe>>) => result.violations
      .map((violation) => `${violation.id}: ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`);

    await openRunPanel(page);
    expect(violations(await axe())).toEqual([]);
    await page.goto('/#/settings');
    await expect(page.getByLabel('Volle Läufe als Commit festhalten')).toBeVisible();
    expect(violations(await axe())).toEqual([]);
    await page.goto('/#/app/order/changes');
    await expect(page.getByRole('main').getByRole('heading', { level: 1 })).toBeVisible();
    expect(violations(await axe())).toEqual([]);
  });
}

test('ein Lauf ohne Bilder zeigt seine Laufzeit und sagt, dass die Bilder vom letzten Lauf mit Bildern sind', async ({ page }) => {
  await openRunPanel(page);
  await only(page, 'order');
  const images = panel(page).getByLabel('Bilder erzeugen');
  await expect(images).toBeChecked();
  await images.uncheck();
  await expect(panel(page)).toContainText('die Bilder bleiben vom letzten Lauf mit Bildern');
  await panel(page).getByLabel('Stand danach als Commit festhalten').uncheck();
  await panel(page).getByRole('button', { name: 'Lauf starten' }).click();

  await expect(panel(page)).toContainText('Laufzeit', { timeout: 10_000 });
  await expect(panel(page)).toContainText('ohne Bilder; die Bilder sind vom letzten Lauf mit Bildern');
  await expect(panel(page)).toContainText('Der Lauf ist fertig.', { timeout: 120_000 });
  await expect(panel(page).locator('.phases .time').first()).toHaveText(/\d+ s/);
});

test('das Log des Servers ist aus den Einstellungen erreichbar und durchsuchbar', async ({ page }) => {
  await page.goto('/#/settings');
  await page.getByRole('link', { name: 'Log des Servers' }).click();
  await expect(main(page).getByRole('heading', { name: 'Log des Servers' })).toBeVisible();
  await expect(main(page)).toContainText('e2e-log');
  await main(page).getByLabel('Im Log suchen').fill('full run');
  await expect(main(page).locator('pre.log')).toContainText('full run');
  const results = await new AxeBuilder({ page }).include('main').analyze();
  expect(results.violations).toEqual([]);
});

test('ein Lauf, dessen Systemüberblick scheitert, nennt Code und Meldung; die Systemsicht zeigt den Überblick als veraltet', async ({ page }) => {
  // the server reports a run whose overview could not be made and the overview of an earlier run as outdated; the
  // run itself is covered by the tests of the start of the web UI
  const message = 'DDDLENS-007 the relation from order names the client MissingClient, which the code does not have';
  await page.route('**/api/query/runs/current', (route) => route.fulfill({ json: {
    id: 'failed-overview', running: false, result: 'failed', record: false, build: false, source: null,
    current: false, images: true, started: '2026-12-13T20:00:00Z', finished: '2026-12-13T20:01:00Z',
    applications: [], recorded: null, problem: null, recording: false,
    system: { result: 'failed', message },
  } }));
  await page.route('**/api/query/system', async (route) => {
    const response = await route.fetch();
    await route.fulfill({ response, json: { ...(await response.json()), outdated: message } });
  });

  await page.goto('/#/runs/failed-overview');
  await expect(main(page).getByRole('alert')).toContainText('Der Systemüberblick ist gescheitert');
  await expect(main(page).getByRole('alert')).toContainText(message);
  // no application failed: the head names the overview, not the applications
  await expect(main(page)).toContainText('Die Anwendungen sind fertig; der Systemüberblick ist gescheitert.');
  await expect(main(page)).not.toContainText('bei mindestens einer Anwendung gescheitert');

  await page.goto('/#/system');
  const note = main(page).getByRole('status').filter({ hasText: 'Überblick veraltet' });
  await expect(note).toContainText(message);
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);
});
