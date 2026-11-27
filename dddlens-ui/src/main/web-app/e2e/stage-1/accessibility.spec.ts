import AxeBuilder from '@axe-core/playwright';
import { expect, test } from '@playwright/test';

// Every view of stage 1 meets WCAG 2.1 AA, in the light and the dark appearance (FR-079a).

const VIEWS = [
  '/#/system',
  '/#/app/order',
  '/#/app/order/architecture',
  '/#/app/order/types',
  '/#/app/order/usecase/com.example.orders.application.OrderService',
  '/#/app/order/type/com.example.orders.domain.Order',
  '/#/app/order/interface/com.example.orders.client.PaymentClient',
  '/#/app/shop/part/Ordering',
  '/#/reach/table/payments',
  '/#/app/legacy',
  '/#/search?q=Order',
  '/#/app/order/compare-states',
  '/#/app/order/files',
  '/#/app/order/files?file=export',
  '/#/?change=1',
  '/#/settings',
];

for (const scheme of ['light', 'dark'] as const) {
  for (const view of VIEWS) {
    test(`${view} ist barrierefrei (${scheme})`, async ({ page }) => {
      await page.emulateMedia({ colorScheme: scheme });
      await page.goto(view);
      await expect(page.getByRole('main').getByRole('heading', { level: 1 })).toBeVisible();
      await expect(page.locator('[aria-busy="true"]')).toHaveCount(0);

      // the embedded architecture page runs without scripts (sandbox), axe cannot enter it; the view around it counts
      const result = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).exclude('iframe')
        .analyze();

      expect(result.violations.map((violation) => `${violation.id}: ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`))
        .toEqual([]);
    });
  }
}

for (const scheme of ['light', 'dark'] as const) {
  test(`die Architekturseite selbst ist barrierefrei (${scheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    await page.goto('/#/app/order/architecture');
    const source = await page.getByRole('main').locator('iframe').getAttribute('src');
    expect(source).toMatch(/architecture\.html$/);
    // opened on its own, without the frame, so that axe reaches it
    await page.goto(source ?? '');
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();

    const result = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze();

    expect(result.violations.map((violation) => `${violation.id}: ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`))
      .toEqual([]);
  });
}
