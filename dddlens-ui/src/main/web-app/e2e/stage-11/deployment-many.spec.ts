import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

// Probe of the operations view with many environments: the workspace from serve.mjs deployment-many delivers order
// into eleven environments (dev-a … dev-f, test-1 … test-3, prod-eu, prod-us). From eight environments on the matrix
// and the processes in the environments have one row per environment, grouped by the start of the name; the groups
// open and close by mouse and keyboard, in the light and the dark appearance.

test.use({ baseURL: 'http://127.0.0.1:8700' });
test.describe.configure({ mode: 'serial' });

function main(page: Page) {
  return page.getByRole('main');
}

for (const scheme of ['light', 'dark'] as const) {
  test(`viele Umgebungen stehen als Zeilen, nach Namensanfang gruppiert und klappbar (${scheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    await page.goto('/#/deployment');

    const matrix = main(page).locator('table.matrix.rotated').first();
    await expect(matrix).toBeVisible();
    await expect(main(page).getByText('Ab 8 Umgebungen steht jede Umgebung in einer Zeile')).toBeVisible();
    await expect(matrix.getByRole('columnheader', { name: 'Umgebung' })).toBeVisible();
    await expect(matrix.getByRole('rowheader', { name: 'dev-a' })).toBeVisible();
    const dev = matrix.getByRole('button', { name: /^▾? ?dev \(6\)/ });
    await expect(dev).toHaveAttribute('aria-expanded', 'true');
    await expect(matrix.getByRole('button', { name: /prod \(2\)/ })).toBeVisible();
    await expect(matrix.getByRole('button', { name: /test \(3\)/ })).toBeVisible();
    expect((await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).include('main')
      .analyze()).violations).toEqual([]);

    // closing by keyboard hides the rows of the group, opening shows them again
    await dev.focus();
    await page.keyboard.press('Enter');
    await expect(dev).toHaveAttribute('aria-expanded', 'false');
    await expect(matrix.getByRole('rowheader', { name: 'dev-a' })).toBeHidden();
    await page.keyboard.press(' ');
    await expect(dev).toHaveAttribute('aria-expanded', 'true');
    await expect(matrix.getByRole('rowheader', { name: 'dev-a' })).toBeVisible();

    // the processes in the environments: one row per environment, the process as column; prod-eu differs from
    // dev-f before it, prod-us not from prod-eu
    const processes = main(page).getByRole('region', { name: 'Prozesse in den Umgebungen' }).locator('table');
    await expect(processes.getByRole('columnheader', { name: /Ordering/ })).toBeVisible();
    const prod = processes.getByRole('row').filter({ has: page.getByRole('rowheader', { name: 'prod-eu' }) });
    await expect(prod).toContainText('order 1.3.0');
    await expect(prod).toContainText('abweichende Version');
    await expect(processes.getByRole('row').filter({ has: page.getByRole('rowheader', { name: 'prod-us' }) }))
      .not.toContainText('abweichende Version');
    expect((await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).include('main')
      .analyze()).violations).toEqual([]);
    await page.screenshot({ path: `test-results/deployment-many-${scheme}.png`, fullPage: true });
  });
}

test('ein Klick in der gedrehten Matrix führt zum Ressourcenbaum der Umgebung', async ({ page }) => {
  await page.goto('/#/deployment');
  const matrix = main(page).locator('table.matrix.rotated').first();
  await matrix.getByRole('row').filter({ has: page.getByRole('rowheader', { name: 'test-2' }) })
    .getByRole('link').click();
  await expect(page).toHaveURL(/#\/deployment\/test-2\/order$/);
});
