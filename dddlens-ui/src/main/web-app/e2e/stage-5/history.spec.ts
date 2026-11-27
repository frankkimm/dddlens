import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { execFileSync } from 'node:child_process';
import path from 'node:path';

// Probe of stage 5 (ui-konzept, section 10): the history of an application with three recorded states, the
// development of a key figure, the comparison of two states with marks in the views, removed elements in the older
// state, ending the comparison. The workspace comes from serve.mjs history.

test.use({ baseURL: 'http://127.0.0.1:8696' });
test.describe.configure({ mode: 'serial' });

const HISTORY = path.resolve(__dirname, '../../../../../target/e2e-history');
const CANCEL = 'com.example.shop.application.port.in.CancelOrderUseCase';

function commits(): string[] {
  return execFileSync('git', ['log', '--format=%H'], { cwd: HISTORY, encoding: 'utf8' }).trim().split('\n');
}

function main(page: Page) {
  return page.getByRole('main');
}

test('die Historie zeigt drei Stände mit Kennzahlen und den Verlauf einer Kennzahl', async ({ page }) => {
  await page.goto('/#/app/history/history');

  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('Historie');
  const rows = main(page).locator('tbody tr');
  await expect(rows).toHaveCount(3);
  await expect(rows.first()).toContainText('cancel orders');
  await expect(rows.last()).toContainText('first state');
  await expect(main(page).getByRole('img')).toBeVisible();
  await main(page).getByLabel('Kennzahl').selectOption('useCases');
  await expect(main(page).getByRole('heading', { name: /Verlauf: Anwendungsfälle/ })).toBeVisible();
  await expect(main(page).getByRole('button', { name: 'Vergleichen' })).toBeDisabled();
});

test('ein Stand klappt seine Code-Änderungen auf und nennt, warum keine da sind', async ({ page }) => {
  await page.goto('/#/app/history/history');
  const rows = main(page).locator('tbody tr');
  await expect(rows).toHaveCount(3);
  // the oldest state has no state before it
  await expect(rows.last().getByRole('button', { name: 'Code-Änderungen seit dem vorigen Stand' })).toHaveCount(0);

  const open = rows.first().getByRole('button', { name: 'Code-Änderungen seit dem vorigen Stand' });
  await open.click();
  await expect(open).toHaveAttribute('aria-expanded', 'true');
  // the project of the probe lies inside the repository of the workspace: its states name no commit of their own
  await expect(main(page).locator('tr.code')).toContainText('Projektstand unbekannt');
  await open.click();
  await expect(main(page).locator('tr.code')).toHaveCount(0);
});

test('zwei Stände vergleichen markiert den neuen Anwendungsfall und die neu erreichte Tabelle', async ({ page }) => {
  const [third, , first] = commits();
  await page.goto('/#/app/history/history');
  await main(page).getByRole('checkbox').first().check();
  await main(page).getByRole('checkbox').last().check();
  await main(page).getByRole('button', { name: 'Vergleichen' }).click();

  await expect(page).toHaveURL(new RegExp(`compare=${first}\\.\\.${third}`));
  const bar = page.getByRole('region', { name: 'Vergleich' });
  await expect(bar).toContainText(first.substring(0, 7));
  await expect(bar).toContainText(third.substring(0, 7));
  // the use case itself, not the type of the same name in the findings
  const useCase = main(page).locator('dl-ref', { has: page.locator('a[href*="usecase"]') })
    .filter({ hasText: 'CancelOrder' });
  await expect(useCase.locator('.tag.mark')).toHaveText('neu');
  const differences = page.getByRole('complementary').getByRole('region', { name: 'Unterschiede' });
  await expect(differences).toContainText('CancelOrderUseCase');
  await expect(differences).toContainText('cancellations');

  await useCase.getByRole('link').click();
  await expect(page).toHaveURL(/compare=/);
  await expect(main(page).getByRole('link', { name: /cancellations/ }).locator('.tag.mark')).toHaveText('neu');
});

test('ein entfallenes Element ist im älteren Stand erreichbar; der Vergleich endet nur ausdrücklich', async ({ page }) => {
  const [third, , first] = commits();
  await page.goto(`/#/app/history/usecase/${CANCEL}?compare=${third}..${first}`);

  await expect(page.getByRole('status').filter({ hasText: 'Entfallen' })).toBeVisible();
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('CancelOrder');
  await expect(page.getByRole('region', { name: 'Vergleich' }).locator('.tag.mark')).toHaveText('entfallen');
  await page.goto('/#/system');
  await expect(page).toHaveURL(/compare=/);

  await page.getByRole('button', { name: 'Vergleich beenden' }).click();
  await expect(page.getByRole('region', { name: 'Vergleich' })).toHaveCount(0);
  await expect(page).not.toHaveURL(/compare=/);
});

test('die Historie des Workspace zeigt dieselben Stände', async ({ page }) => {
  await page.goto('/#/history');
  await expect(main(page).locator('tbody tr')).toHaveCount(3);
});

for (const scheme of ['light', 'dark'] as const) {
  test(`Historie und Vergleich sind barrierefrei (${scheme})`, async ({ page }) => {
    const [third, , first] = commits();
    await page.emulateMedia({ colorScheme: scheme });
    const axe = () => new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze();
    const violations = (result: Awaited<ReturnType<typeof axe>>) => result.violations
      .map((violation) => `${violation.id}: ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`);

    await page.goto('/#/app/history/history');
    await expect(main(page).locator('tbody tr')).toHaveCount(3);
    expect(violations(await axe())).toEqual([]);
    await page.goto(`/#/app/history?compare=${first}..${third}`);
    await expect(main(page).locator('.tag.mark').first()).toBeVisible();
    expect(violations(await axe())).toEqual([]);
  });
}

test('die Kopfleiste führt zum Vergleich; während des Vergleichs endet er in seiner Leiste', async ({ page }) => {
  const [third, , first] = commits();
  await page.goto('/#/app/history');
  await page.getByRole('banner').getByRole('button', { name: 'Vergleichen' }).click();
  await expect(page).toHaveURL(/#\/app\/history\/history$/);

  await page.goto(`/#/app/history?compare=${first}..${third}`);
  await expect(page.getByRole('banner').getByRole('button', { name: 'Vergleichen' })).toHaveCount(0);
  await page.getByRole('button', { name: 'Vergleich beenden' }).click();
  await expect(page.getByRole('banner').getByRole('button', { name: 'Vergleichen' })).toBeVisible();
  await expect(page).not.toHaveURL(/compare=/);
});
