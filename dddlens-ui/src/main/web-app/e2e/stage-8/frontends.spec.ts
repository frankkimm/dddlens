import { expect, test, type Page } from '@playwright/test';

// Probe of the views of a frontend (spec 049): the frontend with its routes and drawing, a route with its calls and
// the code at a call, the page of a component and of a service with their code, an operation with the calls of the
// frontend, the description of interfaces and the search. The workspace comes from serve.mjs frontend: the web shop
// of the examples with the order and the payment service.

const BASE = 'http://127.0.0.1:8694';

function main(page: Page) {
  return page.getByRole('main');
}

test('das Frontend zeigt seine Routen und eine Grafik, deren Kästen zu Komponenten und Services führen', async ({ page }) => {
  await page.goto(`${BASE}/#/frontend/shop-web`);

  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('shop-web');
  await expect(main(page).getByRole('link', { name: '/orders', exact: true })).toBeVisible();
  const drawing = main(page).locator('dl-graph').first();
  await expect(drawing.locator('polyline').first()).toBeAttached();
  await drawing.getByRole('link', { name: /OrdersService/ }).click();

  await expect(page).toHaveURL(/#\/frontend\/shop-web\/element\/OrdersService$/);
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('OrdersService');
});

test('die Bilder von Frontend und Route kommen von PlantUML, solange die Einstellung nichts anderes sagt', async ({ page }) => {
  for (const view of ['frontend/shop-web', 'frontend/shop-web/route/orders']) {
    await page.goto(`${BASE}/#/${view}`);
    await expect(main(page).locator('dl-diagrams img').first()).toHaveAttribute('src', /\.plantuml\.svg$/);
  }

  await page.evaluate(() => localStorage.setItem('dddlens.imageForm', 'nomnoml'));
  await page.reload();
  await expect(main(page).locator('dl-diagrams img').first()).toHaveAttribute('src', /(?<!\.plantuml)\.svg$/);
  await page.evaluate(() => localStorage.removeItem('dddlens.imageForm'));
});

test('eine Route zeigt ihre Komponenten als Links und den Code an einem Aufruf', async ({ page }) => {
  await page.goto(`${BASE}/#/frontend/shop-web/route/orders`);

  await expect(main(page).getByRole('link', { name: 'OrdersPage', exact: true }).first()).toBeVisible();
  const calls = main(page).locator('dl-call-table').first();
  await calls.getByRole('button', { name: 'Code' }).first().click();
  const excerpt = calls.locator('dl-source-code');
  await expect(excerpt.locator('.line.mark')).toHaveCount(1);
  await expect(excerpt.getByRole('button', { name: 'In IDE öffnen' })).toBeVisible();
  await calls.getByRole('button', { name: 'Code' }).first().click();
  await expect(calls.locator('dl-source-code')).toHaveCount(0);
});

test('die Seite eines Service zeigt Nutzer, Routen, Aufrufe und den Code mit der Deklaration', async ({ page }) => {
  await page.goto(`${BASE}/#/frontend/shop-web/element/OrdersService`);

  await expect(main(page).locator('.chip').first()).toHaveText('Service');
  await expect(main(page).getByRole('heading', { name: 'Genutzt von' })).toBeVisible();
  await expect(main(page).getByRole('link', { name: 'OrdersPage', exact: true }).first()).toBeVisible();
  await expect(main(page).getByRole('link', { name: '/orders', exact: true }).first()).toBeVisible();
  await expect(main(page).locator('dl-call-table')).toBeVisible();
  const code = main(page).locator('dl-source-code').last();
  await expect(code.locator('.line.mark')).toContainText('class OrdersService');
});

test('die Seite einer Komponente führt zu dem, was sie nutzt', async ({ page }) => {
  await page.goto(`${BASE}/#/frontend/shop-web/element/OrdersPage`);

  await expect(main(page).locator('.chip').first()).toHaveText('Komponente');
  await main(page).getByRole('link', { name: 'OrdersService', exact: true }).first().click();
  await expect(page).toHaveURL(/element\/OrdersService$/);
});

test('eine Operation nennt die Aufrufe des Frontends mit Code', async ({ page }) => {
  await page.goto(`${BASE}/#/operation/Orders%20API%23getOrder`);

  const calls = main(page).locator('dl-call-table');
  await expect(calls.getByRole('link', { name: 'OrdersService' })).toBeVisible();
  await calls.getByRole('button', { name: 'Code' }).first().click();
  await expect(calls.locator('dl-source-code .line.mark')).toHaveCount(1);
});

test('die Suche findet Komponenten und Services', async ({ page }) => {
  await page.goto(`${BASE}/#/search?q=OrdersService`);

  await expect(main(page).getByRole('link', { name: 'OrdersService', exact: true })).toBeVisible();
  await main(page).getByRole('link', { name: 'OrdersService', exact: true }).click();
  await expect(page).toHaveURL(/element\/OrdersService$/);
});
