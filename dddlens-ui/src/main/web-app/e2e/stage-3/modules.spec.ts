import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';

// Probe of the proposal from the modules: the application "modules" is the shop cut into Maven modules by subject,
// without declared parts (serve.mjs edit). "Rules and parts" proposes one part per subject and a shared kernel; a
// proposal is adopted with another name through the panel with preview.

test.use({ baseURL: 'http://127.0.0.1:8697' });
test.describe.configure({ mode: 'serial' });

const EDIT = path.resolve(__dirname, '../../../../../target/e2e-edit');
const VIEW = '/#/app/modules/rules';

function file(): string {
  return readFileSync(path.join(EDIT, 'modules.yaml'), 'utf8');
}

function proposals(page: Page) {
  return page.getByRole('main').getByRole('region', { name: /Vorschlag aus den Modulen/ });
}

function panel(page: Page) {
  return page.getByRole('dialog');
}

test('Regeln und Teile schlägt je Fachbereich einen Teil und einen Shared Kernel vor', async ({ page }) => {
  await page.goto(VIEW);
  await expect(proposals(page)).toBeVisible({ timeout: 60_000 });
  await expect(proposals(page)).toContainText('billing');
  await expect(proposals(page)).toContainText('catalog');
  await expect(proposals(page)).toContainText('shipping-adapter, shipping-application, shipping-domain');
  await expect(proposals(page)).toContainText('Shared Kernel');
  await expect(proposals(page).getByRole('button', { name: /Teil übernehmen/ })).toHaveCount(4);
});

test('ein Vorschlag wird mit anderem Namen übernommen: Vorschau, nur der Teil, schneller Lauf', async ({ page }) => {
  await page.goto(VIEW);
  await proposals(page).getByRole('button', { name: 'Teil übernehmen shipping' }).click();
  await expect(panel(page).getByLabel('Name', { exact: true })).toHaveValue('shipping');
  await panel(page).getByLabel('Name', { exact: true }).fill('versand');
  await expect(panel(page).locator('.excerpt, pre').first()).toContainText(
    'modules: [shipping-adapter, shipping-application, shipping-domain]', { timeout: 60_000 });
  await expect(panel(page).locator('.excerpt, pre').first()).toContainText('name: versand');
  expect(file()).not.toContain('versand');

  await panel(page).getByRole('button', { name: 'Speichern' }).click();
  await expect(panel(page)).toBeHidden();
  await expect(page.getByRole('status')).toContainText('Übernommen', { timeout: 60_000 });
  expect(file()).toContain('  - name: versand\n    modules: [shipping-adapter, shipping-application, shipping-domain]\n');

  await page.goto(VIEW);
  await expect(page.getByRole('main')).toContainText('versand');
  await expect(proposals(page).getByRole('button', { name: /Teil übernehmen/ })).toHaveCount(3);
});

for (const scheme of ['light', 'dark'] as const) {
  test(`Vorschlag aus den Modulen ist barrierefrei (${scheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    await page.goto(VIEW);
    await expect(proposals(page)).toBeVisible({ timeout: 60_000 });
    const axe = () => new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze();
    const violations = (result: Awaited<ReturnType<typeof axe>>) => result.violations
      .map((violation) => `${violation.id}: ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`);
    expect(violations(await axe())).toEqual([]);

    await proposals(page).getByRole('button', { name: 'Teil übernehmen billing' }).click();
    await expect(panel(page).getByLabel('Gemeinsamer Teil (Shared Kernel)')).not.toBeChecked();
    expect(violations(await axe())).toEqual([]);
    await page.keyboard.press('Escape');
  });
}
