import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';

// Probe of setting the access of a table: "Beheben …" at a table of a use case chooses read, write or no access for
// the port method, shows the change of the configuration, saves it and the view marks the table as set after the
// quick run. The workspace is a copy in target/e2e-edit (serve.mjs edit).

test.use({ baseURL: 'http://127.0.0.1:8697' });
test.describe.configure({ mode: 'serial' });

const EDIT = path.resolve(__dirname, '../../../../../target/e2e-edit');
const FIND = '/#/app/adapters/usecase/com.example.shop.application.port.in.FindOrderUseCase';

function file(name: string): string {
  return readFileSync(path.join(EDIT, name), 'utf8');
}

function panel(page: Page) {
  return page.getByRole('dialog');
}

async function openAccess(page: Page) {
  await page.goto(FIND);
  await page.getByRole('main').getByRole('button', { name: 'Zugriff auf orders beheben' }).click();
  const methods = panel(page).getByRole('group', { name: 'Port-Methode' });
  await expect(methods).toBeVisible({ timeout: 60_000 });
  const first = methods.getByRole('radio').first();
  if (!(await first.isChecked())) {
    await first.check();
  }
}

test('die Zugriffsart einer Tabelle wird über Beheben festgelegt: Vorschau, schneller Lauf, festgelegt', async ({ page }) => {
  const before = file('adapters.yaml');
  await openAccess(page);
  await expect(panel(page)).toContainText('abgeleitet: Lesen');

  await panel(page).getByRole('group', { name: 'Zugriff auf die Tabelle' }).getByText('Schreiben').click();
  const added = panel(page).locator('.diff .added');
  await expect(added.filter({ hasText: 'useCases:' })).toHaveCount(1);
  await expect(added.filter({ hasText: 'method: com.example.shop.application.port.out.' })).toContainText('write');
  expect(file('adapters.yaml')).toEqual(before);

  await panel(page).getByRole('button', { name: 'Speichern' }).click();
  await expect(panel(page)).toBeHidden();
  await expect(page.getByRole('status')).toContainText('Übernommen', { timeout: 60_000 });
  expect(file('adapters.yaml')).toContain('    access:\n      - { method: com.example.shop.application.port.out.');

  await page.goto(FIND);
  const orders = page.getByRole('main').locator('.table-box').filter({ hasText: 'orders' }).first();
  await expect(orders).toContainText('festgelegt');
  await expect(orders).toContainText('schreibt');
});

test('die Festlegung lässt sich wieder entfernen', async ({ page }) => {
  await openAccess(page);
  await expect(panel(page)).toContainText('festgelegt: Schreiben');
  await panel(page).getByText('Festlegung entfernen').click();
  await expect(panel(page).locator('.diff .removed').filter({ hasText: 'method: com.example.shop.application.port.out.' }))
    .toHaveCount(1);
  await panel(page).getByRole('button', { name: 'Speichern' }).click();
  await expect(page.getByRole('status')).toContainText('Übernommen', { timeout: 60_000 });
  expect(file('adapters.yaml')).not.toContain('- { method: ');
});

for (const scheme of ['light', 'dark'] as const) {
  test(`Panel Zugriff festlegen ist barrierefrei (${scheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    await openAccess(page);
    await panel(page).getByRole('group', { name: 'Zugriff auf die Tabelle' }).getByText('Kein Zugriff').click();
    await expect(panel(page).locator('.change .diff, .change .note').first()).toBeVisible();
    const result = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze();
    expect(result.violations.map((violation) => `${violation.id}: ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`))
      .toEqual([]);
    await page.keyboard.press('Escape');
    await expect(panel(page)).toBeHidden();
  });
}
