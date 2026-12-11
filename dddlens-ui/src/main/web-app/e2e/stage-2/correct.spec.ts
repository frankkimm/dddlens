import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { appendFileSync, readFileSync, renameSync } from 'node:fs';
import path from 'node:path';

// Probe of stage 2 (ui-konzept, section 10): fixing findings and open ends in the configuration, with preview, quick
// run and the cases where nothing is written. The workspace is a copy in target/e2e-edit (serve.mjs edit).

test.use({ baseURL: 'http://127.0.0.1:8697' });
test.describe.configure({ mode: 'serial' });

const EDIT = path.resolve(__dirname, '../../../../../target/e2e-edit');
const ORDER = 'com.example.orders.application';

function file(name: string): string {
  return readFileSync(path.join(EDIT, name), 'utf8');
}

/** The lines of the new text that the old one does not have; fails if a line of the old one is missing. */
function added(before: string, after: string): string[] {
  const old = before.split('\n');
  const lines: string[] = [];
  for (const line of after.split('\n')) {
    if (old.length > 0 && old[0] === line) {
      old.shift();
    } else {
      lines.push(line);
    }
  }
  expect(old, 'lines removed').toEqual([]);
  return lines;
}

function panel(page: Page) {
  return page.getByRole('dialog');
}

function status(page: Page) {
  return page.getByRole('status');
}

async function openPanel(page: Page, view: string, button: RegExp) {
  await page.goto(view);
  await page.getByRole('main').getByRole('button', { name: button }).click();
  await expect(panel(page).getByRole('group', { name: 'Was soll geschehen?' })).toBeVisible();
}

test('ein Befund wird mit einer Rolle behoben: Vorschau, nur der Eintrag, schneller Lauf, Befund weg', async ({ page }) => {
  const before = file('order.yaml');
  await openPanel(page, `/#/app/order/type/${ORDER}.OrderEvents`, /^Beheben/);

  await panel(page).getByText('Rolle vergeben').click();
  await panel(page).getByLabel('Rolle', { exact: true }).selectOption('SECONDARY_PORT');
  await expect(panel(page).locator('.diff')).toContainText('{ class: application.OrderEvents, role: SECONDARY_PORT }');
  await expect(panel(page)).toContainText('Alles Übrige in der Datei bleibt unverändert.');
  expect(file('order.yaml')).toEqual(before);

  await panel(page).getByRole('button', { name: 'Speichern' }).click();
  await expect(panel(page)).toBeHidden();
  // a quick run may be over before the saved note is looked at; then it is replaced already
  await expect(status(page)).toContainText(/Gespeichert in|Übernommen/);
  await expect(status(page)).toContainText('Übernommen', { timeout: 30_000 });

  expect(added(before, file('order.yaml'))).toEqual(['  - { class: application.OrderEvents, role: SECONDARY_PORT }']);
  await expect(page.getByRole('main')).toContainText('SECONDARY_PORT');
  await expect(page.getByRole('main').getByRole('button', { name: 'Rolle ändern …' })).toBeEnabled();
  await page.goto('/#/app/order');
  await expect(page.getByRole('main')).toContainText('schneller Lauf');
});

test('eine ungültige Rolle wird abgelehnt und nichts geschrieben', async ({ page }) => {
  const before = file('order.yaml');
  await openPanel(page, `/#/app/order/type/${ORDER}.Payments`, /^Beheben/);

  await panel(page).getByText('Rolle vergeben').click();
  await panel(page).getByLabel('Rolle', { exact: true }).selectOption('AGGREGATE_ROOT');

  await expect(panel(page).getByRole('alert')).toContainText('Identitätsfeld');
  await expect(panel(page).getByRole('button', { name: 'Speichern' })).toBeDisabled();
  await page.keyboard.press('Escape');
  await expect(panel(page)).toBeHidden();
  expect(file('order.yaml')).toEqual(before);
});

test('eine Rolle aus dem Code lässt sich nicht ändern', async ({ page }) => {
  await page.goto('/#/app/markers/type/com.example.order.domain.Order');

  await expect(page.getByRole('main').getByRole('button', { name: /Rolle ändern|Beheben/ })).toBeDisabled();
  await expect(page.getByRole('main')).toContainText('Code');
});

test('ein Typ wechselt in einen anderen Teil, beide Listen ändern sich', async ({ page }) => {
  await openPanel(page, '/#/app/shop/type/com.example.shop.application.port.out.PaymentPort', /Rolle ändern/);

  await panel(page).getByText('Nur einem Teil zuordnen').click();
  await panel(page).getByLabel('Teil', { exact: true }).selectOption('Ordering');
  await expect(panel(page).locator('.diff .added').filter({ hasText: 'classes: [application.port.out.PaymentPort]' })).toHaveCount(1);
  await expect(panel(page).locator('.diff .removed')).toContainText('classes: [application.port.out.PaymentPort]');
  await panel(page).getByRole('button', { name: 'Speichern' }).click();

  await expect(status(page)).toContainText('Übernommen', { timeout: 30_000 });
  expect(file('shop.yaml')).toContain('    classes: [application.port.out.PaymentPort]\n');
});

test('eine außerhalb geänderte Datei wird nicht überschrieben; Neu laden zeigt den aktuellen Stand', async ({ page }) => {
  await openPanel(page, `/#/app/order/type/${ORDER}.Payments`, /^Beheben/);
  await panel(page).getByText('Ausnehmen').click();
  await expect(panel(page).locator('.diff')).toContainText('role: IGNORE');

  appendFileSync(path.join(EDIT, 'order.yaml'), '# edited outside\n');
  await panel(page).getByRole('button', { name: 'Speichern' }).click();
  await expect(panel(page).getByRole('alert')).toContainText('Nicht gespeichert');
  expect(file('order.yaml')).not.toContain('role: IGNORE');

  await panel(page).getByRole('button', { name: 'Neu laden' }).click();
  await expect(panel(page).locator('.diff')).toContainText('role: IGNORE');
  await panel(page).getByRole('button', { name: 'Speichern' }).click();
  await expect(status(page)).toContainText('Übernommen', { timeout: 30_000 });
  expect(file('order.yaml')).toContain('{ class: application.Payments, role: IGNORE }');
  expect(file('order.yaml')).toContain('# edited outside\n');
});

test('ein gescheiterter schneller Lauf behält die Korrektur und lässt sich wiederholen', async ({ page }) => {
  const sources = path.join(EDIT, 'fragile', 'src');
  renameSync(sources, sources + '-away');
  try {
    await openPanel(page, `/#/app/fragile/type/${ORDER}.OrderEvents`, /^Beheben/);
    await panel(page).getByText('Rolle vergeben').click();
    await panel(page).getByLabel('Rolle', { exact: true }).selectOption('SECONDARY_PORT');
    await expect(panel(page).locator('.diff')).toBeVisible();
    await panel(page).getByRole('button', { name: 'Speichern' }).click();

    await expect(status(page)).toContainText('gescheitert', { timeout: 30_000 });
    expect(file('fragile.yaml')).toContain('{ class: application.OrderEvents, role: SECONDARY_PORT }');
  } finally {
    renameSync(sources + '-away', sources);
  }
  await status(page).getByRole('button', { name: 'Erneut versuchen' }).click();
  await expect(status(page)).toContainText('Übernommen', { timeout: 30_000 });
});

test('Vorschläge der Analyse: ignorieren, wieder zeigen und übernehmen', async ({ page }) => {
  await page.goto('/#/app/adapters/analysis');
  await page.getByRole('button', { name: 'Analyse starten' }).click();
  const rows = page.getByRole('main').getByRole('row');
  const summary = rows.filter({ hasText: 'OrderSummary' });
  await expect(summary).toContainText('READ_MODEL', { timeout: 60_000 });

  await summary.getByRole('button', { name: 'ignorieren' }).click();
  await expect(summary).toHaveCount(0);
  await page.getByRole('main').getByLabel(/Ignorierte zeigen/).check();
  await expect(summary).toContainText('ignoriert');

  await summary.getByRole('button', { name: 'Übernehmen …' }).click();
  await expect(panel(page).getByRole('radio', { name: /Vorschlag der Analyse übernehmen/ })).toBeChecked();
  // the entry with the other role is replaced in place
  await expect(panel(page).locator('.diff')).toContainText('{ class: application.model.OrderSummary, role: READ_MODEL }');
  await panel(page).getByRole('button', { name: 'Speichern' }).click();
  await expect(status(page)).toContainText('Übernommen', { timeout: 30_000 });
  expect(file('adapters.yaml')).toContain('{ class: application.model.OrderSummary, role: READ_MODEL }');
  expect(file('adapters.yaml')).not.toContain('OrderSummary, role: VALUE_OBJECT');
});

for (const scheme of ['light', 'dark'] as const) {
  test(`Panel und Vorschläge sind barrierefrei (${scheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    await openPanel(page, '/#/app/order/type/com.example.orders.domain.Order', /Rolle ändern/);
    await panel(page).getByText('Rolle vergeben').click();
    await panel(page).getByLabel('Rolle', { exact: true }).selectOption('ENTITY');
    await expect(panel(page).locator('.change .diff, .change .note').first()).toBeVisible();
    const axe = () => new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze();
    const violations = (result: Awaited<ReturnType<typeof axe>>) => result.violations
      .map((violation) => `${violation.id}: ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`);

    expect(violations(await axe())).toEqual([]);
    await page.keyboard.press('Escape');
    await page.goto('/#/app/adapters/analysis');
    await expect(page.getByRole('main').getByRole('heading', { level: 1 })).toBeVisible();
    expect(violations(await axe())).toEqual([]);
  });
}
