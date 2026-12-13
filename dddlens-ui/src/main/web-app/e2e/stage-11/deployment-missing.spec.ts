import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

// Probe of the operations view without the module for deliveries: the workspace from serve.mjs deployment-missing
// names deliveries, but the module cannot be resolved, as in a container without network access. The web UI starts
// all the same, keeps the entry in the navigation and explains the finding, in the light and the dark appearance.

test.use({ baseURL: 'http://127.0.0.1:8690' });
test.describe.configure({ mode: 'serial' });

function main(page: Page) {
  return page.getByRole('main');
}

for (const scheme of ['light', 'dark'] as const) {
  test(`ohne Erweiterung für Auslieferungen startet die UI und erklärt den Befund (${scheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    await page.goto('/#/');

    await page.getByRole('navigation').getByRole('link', { name: /^Betrieb/ }).click();
    await expect(main(page).getByRole('heading', { level: 1 })).toHaveText('Betrieb');
    const note = main(page).getByRole('note').filter({ hasText: 'Erweiterung für Auslieferungen' });
    await expect(note).toBeVisible();
    await expect(note).toContainText('Maven-Repository');
    const finding = main(page).getByRole('row').filter({ hasText: 'no extension for deliveries is loaded' });
    await expect(finding).toContainText('dddlens-deployment');
    await expect(finding).toContainText('local Maven repository');
    expect((await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).include('main')
      .analyze()).violations).toEqual([]);
  });
}
