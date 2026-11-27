import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { createHash } from 'node:crypto';
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs';
import path from 'node:path';

// Probe of stage 6 (ui-konzept, section 6): from the start page without workspace through the four steps of the
// wizard to the system view; the project folder stays unchanged; a second application is added to the workspace file
// with its comments. The folders come from serve.mjs wizard.

test.use({ baseURL: 'http://127.0.0.1:8695' });
test.describe.configure({ mode: 'serial' });

const WIZARD = path.resolve(__dirname, '../../../../../target/e2e-wizard');
const ORDERS = path.join(WIZARD, 'projects', 'orders');
const BILLING = path.join(WIZARD, 'projects', 'billing');
const DOCUMENTATION = path.join(WIZARD, 'architecture');
const WORKSPACE = path.join(DOCUMENTATION, 'dddlens-workspace.yaml');

function main(page: Page) {
  return page.getByRole('main');
}

/** Hashes of all files below a folder, to show that nothing was changed in it. */
function hashes(folder: string): Record<string, string> {
  const result: Record<string, string> = {};
  for (const entry of readdirSync(folder, { recursive: true }) as string[]) {
    const file = path.join(folder, entry);
    if (statSync(file).isFile()) {
      result[entry] = createHash('sha256').update(readFileSync(file)).digest('hex');
    }
  }
  return result;
}

test('der Wizard baut aus einem Projektordner einen Workspace bis zur Systemsicht und ändert den Ordner nicht', async ({ page }) => {
  test.setTimeout(240_000);
  const before = hashes(ORDERS);
  await page.goto('/#/');
  await main(page).getByRole('link', { name: 'Wizard starten' }).click();

  await main(page).getByLabel('Dokumentationsordner *').fill(DOCUMENTATION);
  await main(page).getByLabel('Projekte *').fill(`${ORDERS}\n${path.join(WIZARD, 'missing')}\nhttps://127.0.0.1:9/nothing.git`);
  await main(page).getByRole('button', { name: 'Prüfen' }).click();
  await expect(main(page)).toContainText('Legt eine neue Workspace-Datei an');
  await expect(main(page)).toContainText('Ordner nicht gefunden.');
  await expect(main(page)).toContainText('Das Repository antwortet nicht');
  await expect(main(page).getByLabel('Git-Repository im Dokumentationsordner anlegen', { exact: false })).not.toBeChecked();
  await main(page).getByLabel('Art').selectOption('SOURCES');
  await main(page).getByRole('button', { name: 'Weiter' }).click();

  await expect(main(page).getByLabel('Name *')).toHaveValue('example-order-adapters');
  await main(page).getByLabel('Name *').fill('orders');
  await main(page).getByRole('button', { name: 'Speichern und weiter' }).click();

  await expect(main(page)).toContainText('Konfiguration geschrieben:', { timeout: 120_000 });
  await expect(main(page)).toContainText('Profil:');
  await main(page).getByRole('button', { name: 'Weiter' }).click();

  await expect(main(page)).toContainText('In den Projektordnern wurde nichts geändert.', { timeout: 120_000 });
  await main(page).getByRole('button', { name: 'Fertig: zur Systemsicht' }).click();
  await expect(page).toHaveURL(/#\/system/);
  await expect(main(page)).toContainText('orders');

  expect(readFileSync(WORKSPACE, 'utf8')).toContain('name: orders');
  expect(existsSync(path.join(DOCUMENTATION, 'orders.yaml'))).toBe(true);
  expect(existsSync(path.join(DOCUMENTATION, '.git'))).toBe(false);
  expect(hashes(ORDERS)).toEqual(before);
});

test('ein Name wird geprüft, bevor etwas geschrieben wird, und ein Build-Befehl lässt sich testen', async ({ page }) => {
  const workspace = readFileSync(WORKSPACE, 'utf8');
  await page.goto('/#/wizard?add=1');
  await expect(main(page).getByLabel('Dokumentationsordner *')).toHaveValue(DOCUMENTATION);
  await main(page).getByLabel('Projekte *').fill(BILLING);
  await main(page).getByRole('button', { name: 'Prüfen' }).click();
  await expect(main(page)).toContainText('Ergänzt die vorhandene Workspace-Datei');
  await main(page).getByLabel('Art').selectOption('CUSTOM_BUILD');
  await main(page).getByRole('button', { name: 'Weiter' }).click();

  await main(page).getByLabel('Build-Befehl *').fill('node -e "console.log(42)"');
  await main(page).getByRole('button', { name: 'Befehl testen' }).click();
  await expect(main(page)).toContainText('Der Befehl lief erfolgreich.', { timeout: 60_000 });
  await main(page).getByLabel('Name *').fill('orders');
  await main(page).getByRole('button', { name: 'Speichern und weiter' }).click();

  await expect(main(page).getByRole('alert')).toContainText('Name ist schon vergeben');
  expect(readFileSync(WORKSPACE, 'utf8')).toBe(workspace);
});

test('„Anwendung hinzufügen …“ ergänzt die Workspace-Datei und behält ihre Kommentare', async ({ page }) => {
  test.setTimeout(240_000);
  const before = readFileSync(WORKSPACE, 'utf8');
  await page.goto('/#/system');
  await page.getByRole('link', { name: 'Anwendung hinzufügen …' }).click();
  await main(page).getByLabel('Projekte *').fill(BILLING);
  await main(page).getByRole('button', { name: 'Prüfen' }).click();
  await main(page).getByLabel('Art').selectOption('SOURCES');
  await main(page).getByRole('button', { name: 'Weiter' }).click();
  await main(page).getByLabel('Name *').fill('billing');
  await main(page).getByRole('button', { name: 'Speichern und weiter' }).click();
  await expect(main(page)).toContainText('Konfiguration geschrieben:', { timeout: 120_000 });

  const after = readFileSync(WORKSPACE, 'utf8');
  expect(after.startsWith(before.trimEnd())).toBe(true);
  expect(after).toContain('# Workspace of dddlens, created by the wizard');
  expect(after).toContain('name: billing');
});

for (const scheme of ['light', 'dark'] as const) {
  test(`der Wizard ist barrierefrei (${scheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    const axe = () => new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze();
    const violations = (result: Awaited<ReturnType<typeof axe>>) => result.violations
      .map((violation) => `${violation.id}: ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`);

    await page.goto('/#/wizard?add=1');
    await expect(main(page).getByLabel('Dokumentationsordner *')).toHaveValue(DOCUMENTATION);
    await main(page).getByLabel('Projekte *').fill(BILLING);
    await main(page).getByRole('button', { name: 'Prüfen' }).click();
    await expect(main(page).getByLabel('Art')).toBeVisible();
    expect(violations(await axe())).toEqual([]);
    await main(page).getByRole('button', { name: 'Weiter' }).click();
    await expect(main(page).getByLabel('Name *')).toBeVisible();
    expect(violations(await axe())).toEqual([]);
  });
}
