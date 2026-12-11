import { expect, test, type Page } from '@playwright/test';
import path from 'node:path';

// Probe of stage 1 (ui-konzept, section 10): start and explore without writing.

const ORDER_SERVICE = 'com.example.orders.application.OrderService';
const ORDER = 'com.example.orders.domain.Order';
const PAYMENT_SERVICE = 'com.example.billing.application.PaymentService';

function main(page: Page) {
  return page.getByRole('main');
}

/** The card of an application in the system view, found by its name. */
function card(page: Page, name: string) {
  return main(page).locator('a.appcard').filter({ has: page.locator('b', { hasText: new RegExp('^' + name + '$') }) });
}

function crumbs(page: Page) {
  return page.getByRole('navigation', { name: 'Weg' }).getByRole('listitem');
}

test('die Systemsicht zeigt alle Anwendungen mit dem Ergebnis ihres letzten Laufs', async ({ page }) => {
  await page.goto('/#/system');

  await expect(main(page).getByRole('heading', { name: 'System', level: 1 })).toBeVisible();
  for (const name of ['order', 'billing', 'shop', 'markers', 'legacy', 'inventory']) {
    await expect(card(page, name)).toBeVisible();
  }
  await expect(card(page, 'legacy')).toContainText('LAUF GESCHEITERT');
  await expect(card(page, 'inventory')).toContainText('NOCH KEIN LAUF');
  await expect(main(page).getByRole('heading', { name: 'Beziehungen' })).toBeVisible();
});

test('die Startadresse führt bei offenem Workspace zur Systemsicht und merkt sich die Datei', async ({ page }) => {
  await page.goto('/#/');

  await expect(page).toHaveURL(/#\/system$/);
  await expect(main(page).getByRole('heading', { name: 'System', level: 1 })).toBeVisible();
  expect(await page.evaluate(() => localStorage.getItem('dddlens.recent'))).toContain('e2e-workspace.yaml');
});

test('hinab bis zum Typ, zweimal zurück, einmal vorwärts und als Lesezeichen', async ({ page }) => {
  await page.goto('/#/system');
  await card(page, 'order').click();
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('order');

  await main(page).getByRole('link', { name: 'OrderService', exact: true }).first().click();
  await expect(page).toHaveURL(new RegExp(`/app/order/usecase/${ORDER_SERVICE}`));
  await expect(crumbs(page)).toHaveText(['System', 'order', 'OrderService']);

  await main(page).getByRole('link', { name: /^Order\b/ }).filter({ hasText: 'AGGREGATE_ROOT' }).click();
  await expect(page).toHaveURL(new RegExp(`/app/order/type/${ORDER}$`));
  await expect(main(page).getByRole('heading', { level: 1 })).toHaveText('Order');

  await page.goBack();
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('OrderService');
  await page.goBack();
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('order');
  await page.goForward();
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('OrderService');

  await page.reload();
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('OrderService');
  await expect(crumbs(page)).toHaveText(['System', 'order', 'OrderService']);
});

test('der Typ zeigt Rolle, Quelle, Anwendungsfälle und seinen Code', async ({ page }) => {
  await page.goto(`/#/app/order/type/${ORDER}`);

  await expect(main(page).getByText('AGGREGATE_ROOT')).toBeVisible();
  await expect(main(page).getByRole('link', { name: 'OrderService' }).first()).toBeVisible();
  await expect(main(page).locator('pre.code')).toContainText('record Order(OrderId id');
  // the server opens the IDE; the probe does not start a program on this computer
  await expect(main(page).getByRole('button', { name: 'In IDE öffnen' })).toBeVisible();
});

test('eine Rolle aus dem Code ist als solche erklärt', async ({ page }) => {
  await page.goto('/#/app/markers/type/com.example.order.domain.Order');

  await expect(main(page).getByText('Code (DLC)')).toBeVisible();
  await expect(main(page).getByText(/Code gilt vor der Konfiguration/)).toBeVisible();
});

test('ein Anwendungsfall zeigt Linien zwischen den Kästen und den Code an einem Aufruf', async ({ page }) => {
  await page.goto(`/#/app/order/usecase/${ORDER_SERVICE}`);

  await expect(main(page).locator('svg.links path.line').first()).toBeAttached();
  const calls = main(page).locator('section', { has: page.getByRole('heading', { name: 'Aufrufe' }) });
  await expect(calls.getByRole('row').nth(1)).toContainText('→');
  await calls.getByRole('button', { name: 'Code' }).first().click();
  const excerpt = calls.locator('dl-source-code');
  await expect(excerpt.locator('.line.mark')).toHaveCount(1);
  await expect(excerpt.getByRole('button', { name: 'In IDE öffnen' })).toBeVisible();
});

test('seitwärts in die aufgerufene Anwendung und auf dem Weg zurück', async ({ page }) => {
  await page.goto(`/#/app/order/usecase/${ORDER_SERVICE}`);
  const started = main(page).locator('section', { hasText: 'Startet in anderen Anwendungen' });
  await started.getByRole('link', { name: 'PaymentService' }).click();

  await expect(page).toHaveURL(new RegExp(`/app/billing/usecase/${PAYMENT_SERVICE}\\?from=order`));
  await expect(crumbs(page)).toHaveText(['System', 'billing', 'PaymentService']);
  await expect(main(page).locator('section', { hasText: 'Gestartet von' })).toContainText('OrderService');

  await page.getByRole('link', { name: '← zurück zu order' }).click();
  await expect(page).toHaveURL(/\/app\/order$/);
});

test('eine genutzte Schnittstelle führt zum gestarteten Anwendungsfall der anderen Anwendung', async ({ page }) => {
  await page.goto('/#/app/order/interface/com.example.orders.client.PaymentClient');

  await expect(main(page).getByText('Gegenstelle')).toBeVisible();
  await main(page).getByRole('row', { name: /pay/ }).getByRole('link', { name: 'PaymentService' }).click();
  await expect(page).toHaveURL(new RegExp(`/app/billing/usecase/${PAYMENT_SERVICE}`));
});

test('eine Tabelle zeigt alle Anwendungsfälle aller Anwendungen, die sie erreichen', async ({ page }) => {
  await page.goto('/#/reach/table/payments');

  const rows = main(page).getByRole('row');
  await expect(rows.filter({ hasText: 'billing' }).filter({ hasText: 'direkt' })).toContainText('PaymentService');
  await expect(rows.filter({ hasText: 'order' }).filter({ hasText: 'über' })).toContainText('OrderService');
});

test('die Suche findet über alle Anwendungen und öffnet mit der Tastatur', async ({ page }) => {
  await page.goto('/#/system');
  await page.keyboard.press('Control+K');
  await expect(page.getByRole('combobox', { name: 'Suchen' })).toBeFocused();
  await page.keyboard.type('PaymentCl');
  await expect(page.getByRole('group', { name: 'Schnittstellen' }).getByRole('option', { name: /PaymentClient/ }))
    .toBeVisible();
  await page.keyboard.press('Enter');

  await expect(page).toHaveURL(/\/interface\/com\.example\.orders\.client\.PaymentClient/);
});

test('die Suche gruppiert nach Art, nennt die Rolle eines Typs und führt zu weiteren Typen', async ({ page }) => {
  await page.goto('/#/system');
  await page.getByRole('combobox', { name: 'Suchen' }).fill('Order');
  const types = page.getByRole('group', { name: 'Typen' });
  await expect(types.getByRole('option', { name: /^Order AGGREGATE_ROOT · order/ })).toBeVisible();
  await expect(page.getByRole('group', { name: 'Anwendungsfälle' })).toBeVisible();

  const more = types.getByRole('option', { name: /Typen in order anzeigen/ });
  await expect(more).toBeVisible();
  await more.dispatchEvent('mousedown');
  await expect(page).toHaveURL(/\/app\/order\/types\?q=Order/);
  await expect(main(page).getByRole('table')).toBeVisible();
});

test('die Seite aller Treffer zeigt jede Art mit ihrem Hinweis', async ({ page }) => {
  await page.goto('/#/search?q=Order');
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('Order');
  const useCases = main(page).getByRole('region', { name: /Anwendungsfälle/ });
  await expect(useCases.getByRole('link').first()).toBeVisible();
  const types = main(page).getByRole('region', { name: /Typen/ });
  await expect(types.getByText('AGGREGATE_ROOT · order').first()).toBeVisible();
});

test('das System ist gezeichnet, jeder Kasten führt weiter, die Diagramme der Doku stehen in Reitern', async ({ page }) => {
  await page.goto('/#/system');
  const drawing = main(page).getByRole('group', { name: 'System als Grafik' });
  await expect(drawing.locator('a.node.application').first()).toBeVisible();
  await expect(drawing.locator('polyline').first()).toBeAttached();

  const tabs = main(page).getByRole('tablist', { name: 'Diagramme der Doku' });
  await expect(tabs.getByRole('tab', { name: 'Komponenten' })).toHaveAttribute('aria-selected', 'true');
  await expect(main(page).getByRole('tabpanel').locator('img')).toHaveAttribute('src', /system-components/);
  await tabs.getByRole('tab', { name: 'Kontext-Map' }).click();
  await expect(main(page).getByRole('tabpanel').locator('img')).toHaveAttribute('src', /system-context-map/);

  await drawing.locator('a.node.application', { hasText: 'order' }).first().click();
  await expect(page).toHaveURL(/\/app\/order$/);
});

test('die Anwendung zeigt ihre Aggregate zuoberst, gezeichnet und als Liste mit Bestandteilen', async ({ page }) => {
  await page.goto('/#/app/order');
  await expect(main(page).locator('section.card').nth(1).getByRole('heading', { name: 'Aggregate' })).toBeVisible();
  const aggregates = main(page).locator('section[aria-labelledby="aggregates"]');
  await expect(aggregates.getByRole('group', { name: 'Aggregate als Grafik' }).locator('a.node.root').first())
    .toBeVisible();
  await expect(aggregates.getByText(/\d+ schreibend/).first()).toBeVisible();

  const members = aggregates.getByRole('button', { name: /^Bestandteile von / }).first();
  await expect(members).toHaveAttribute('aria-expanded', 'false');
  await members.click();
  await expect(members).toHaveAttribute('aria-expanded', 'true');
  await expect(aggregates.locator('ul.members li').first()).toBeVisible();
});

test('die Typenliste hält ihre Filter in der Adresse', async ({ page }) => {
  await page.goto('/#/app/shop/types');
  await expect(main(page).getByRole('table')).toBeVisible();
  await main(page).getByLabel('nur ohne Rolle').check();

  await expect(page).toHaveURL(/noRole=true/);
  await expect(main(page).getByText('Kein Typ passt zu den Filtern.')).toBeVisible();
  await page.reload();
  await expect(main(page).getByLabel('nur ohne Rolle')).toBeChecked();

  await main(page).getByRole('button', { name: 'Filter zurücksetzen' }).click();
  await expect(page).not.toHaveURL(/noRole/);
  await expect(main(page).getByRole('row')).not.toHaveCount(1);
});

test('ein Teil ist gezeichnet und jeder Kasten führt weiter', async ({ page }) => {
  await page.goto('/#/app/shop/part/Ordering');
  const diagram = main(page).locator('.diagram');
  await expect(diagram).toBeVisible();
  const boxes = diagram.locator('a.node');
  await expect(boxes.first()).toBeVisible();

  await boxes.filter({ hasText: 'AGGREGATE_ROOT' }).first().click();
  await expect(page).toHaveURL(/\/app\/shop\/type\//);
  // the type names its part and on what the part rests
  await expect(main(page).getByText(/über das Aggregat|als Klasse genannt|über das Paket|abgeleitet/)).toBeVisible();
});

test('gescheiterte und noch nie gelaufene Anwendungen nennen ihren Zustand', async ({ page }) => {
  await page.goto('/#/app/legacy');
  await expect(main(page).getByRole('alert')).toContainText('Letzter Lauf gescheitert in der Stufe Auflösung');

  await page.goto('/#/app/inventory');
  await expect(main(page).getByText(/hat sie aber noch nie analysiert/)).toBeVisible();
});

test('ohne Workspace führt die Startseite zum Öffnen eines Workspace', async ({ page }) => {
  await page.goto('http://127.0.0.1:8699/#/');
  await expect(page.getByRole('heading', { name: 'Willkommen bei dddlens' })).toBeVisible();
  await page.getByRole('textbox', { name: 'Workspace-Datei' }).fill(process.env['DDDLENS_PROBE_WORKSPACE'] ?? probeWorkspace());
  await page.getByRole('button', { name: 'Öffnen' }).click();

  await expect(page).toHaveURL(/#\/system$/);
  await expect(page.getByRole('main').locator('a.appcard')).toHaveCount(6);
});

function probeWorkspace(): string {
  const examples = process.env['DDDLENS_EXAMPLES'] ?? path.resolve(__dirname, '../../../../../../dddlens-examples');
  return path.join(examples, 'ui-workspace', 'e2e-workspace.yaml');
}

test('sieben offene Tabs blockieren die Oberfläche nicht', async ({ context }) => {
  // a browser allows six connections to one address; an event stream per tab would leave the seventh tab without one
  for (let tab = 1; tab <= 7; tab++) {
    const page = await context.newPage();
    await page.goto('/#/system');
    await expect(main(page).getByRole('heading', { name: 'System', level: 1 })).toBeVisible({ timeout: 10_000 });
  }
});

test('die Architekturseite ist von der Anwendung aus erreichbar und eingebettet, auch im neuen Tab', async ({ page }) => {
  await page.goto('/#/app/order');
  const button = main(page).getByRole('link', { name: 'Architekturseite' });
  await expect(button).toHaveClass(/primary/);
  await button.click();

  await expect(main(page).getByRole('heading', { name: 'Architekturseite', level: 1 })).toBeVisible();
  const frame = main(page).locator('iframe');
  await expect(frame).toHaveAttribute('src', /architecture\.html$/);
  await expect(page.frameLocator('main iframe').getByRole('heading', { level: 1 })).toContainText('order');
  await expect(main(page).getByRole('link', { name: 'In neuem Tab öffnen' })).toHaveAttribute('href', /architecture\.html$/);
  await expect(main(page).getByRole('button', { name: 'Vollbild' })).toBeVisible();
});
