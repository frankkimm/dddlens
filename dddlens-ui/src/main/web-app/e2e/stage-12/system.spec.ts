import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

// Probe of the specifications of HTTP operations as contracts and of the systems of the boxes. The workspace comes
// from serve.mjs system: the example system-contracts read from its sources, order-adapters, the web shop and the
// planned fraud check in the system shop, payment (by the catalogue), ledger and the bank in billing, invoicing and
// the mail service without system.

test.use({ baseURL: 'http://127.0.0.1:8689' });
test.describe.configure({ mode: 'serial' });

const BILLING = 'rgb(10, 71, 181)';
const SHOP = 'rgb(133, 61, 0)';

function main(page: Page) {
  return page.getByRole('main');
}

function box(page: Page, name: string) {
  return main(page).locator('a.node', { hasText: name }).first();
}

test('die Seite einer Spezifikation nennt Anbieter, Nutzer und Abweichungen', async ({ page }) => {
  await page.goto('/#/specification/Payment%20API');

  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('Payment API');
  await expect(main(page).getByRole('heading', { name: 'Angeboten von' })).toBeVisible();
  await expect(main(page).getByRole('heading', { name: 'Genutzt von' })).toBeVisible();
  await expect(main(page)).toContainText('payment');
  await expect(main(page)).toContainText('order-adapters');
  await expect(main(page)).toContainText('shop-web');
  // the provider with the stage in which its endpoint was found: the spec names /api/payments, the code /payments
  await expect(main(page).getByRole('columnheader', { name: 'Abgleich' })).toBeVisible();
  await expect(main(page)).toContainText('Pfad ohne Server-Basis');
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);

  await page.goto('/#/specification/Archive%20API');
  await expect(main(page)).toContainText('invoicing');
  await expect(main(page)).toContainText('deklariert, kein Client im Code');
  await expect(main(page).getByRole('heading', { name: 'Abweichungen' })).toBeVisible();
});

test('die Systemzeichnung umrandet die Kästen in der Farbe ihres Systems und zeigt die Legende', async ({ page }) => {
  await page.goto('/#/system');

  await expect(box(page, 'payment')).toHaveCSS('border-top-color', BILLING);
  await expect(box(page, 'payment')).toHaveCSS('border-top-width', '3px');
  await expect(box(page, 'ledger')).toHaveCSS('border-top-color', BILLING);
  await expect(box(page, 'bank')).toHaveCSS('border-top-color', BILLING);
  await expect(box(page, 'order-adapters')).toHaveCSS('border-top-color', SHOP);
  await expect(box(page, 'shop-web')).toHaveCSS('border-top-color', SHOP);
  const planned = box(page, 'fraud-check');
  await expect(planned).toHaveCSS('border-top-color', SHOP);
  await expect(planned).toHaveCSS('border-top-style', 'dashed');
  await expect(box(page, 'payment')).toHaveAttribute('title', 'System: Billing');
  await expect(box(page, 'invoicing')).not.toHaveClass(/in-system/);

  const legend = main(page).getByRole('list', { name: 'Systeme' });
  await expect(legend.getByRole('listitem')).toHaveText([/Billing/, /shop/, /ohne Systemangabe/]);
  await expect(main(page)).toContainText('Jeder Kasten ist ein eigener Bounded Context');
  for (const scheme of ['light', 'dark'] as const) {
    await page.emulateMedia({ colorScheme: scheme });
    expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);
  }
  // on the dark surface the dark colors of the systems are lightened
  await page.emulateMedia({ colorScheme: 'dark' });
  await expect(box(page, 'payment')).not.toHaveCSS('border-top-color', BILLING);
  const lightened = await box(page, 'payment').evaluate((element) => getComputedStyle(element).borderTopColor);
  expect(lightened).not.toBe('rgb(0, 0, 0)');
});

test('die Suche findet eine Operation einer Spezifikation, die Beziehung führt zur Spezifikation', async ({ page }) => {
  await page.goto('/#/search?q=monthlyReport');
  const operations = main(page).getByRole('region', { name: /Operationen/ });
  await operations.getByRole('link', { name: /monthlyReport/ }).first().click();
  await expect(page).toHaveURL(/\/operation\//);
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('monthlyReport');

  await page.goto('/#/system');
  await main(page).getByRole('link', { name: 'Ledger API' }).first().click();
  await expect(page).toHaveURL(/\/specification\/Ledger%20API/);
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('Ledger API');
});

test('ein Frontend nennt sein System', async ({ page }) => {
  await page.goto('/#/frontend/shop-web');

  await expect(main(page).locator('.system-line')).toContainText('System: shop');
  await expect(main(page).locator('.system-swatch')).toHaveCSS('border-top-color', SHOP);
});
