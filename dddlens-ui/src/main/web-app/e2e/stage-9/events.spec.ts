import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';

// Probe of the views of contract channels: the list of the workspace, the page of one contract channel with senders
// and receivers, the channels of an application and "Beheben …", which declares an external system at the contract
// channel in the workspace file. The workspace comes from serve.mjs events: the stock service with its AsyncAPI
// description, the warehouse receiving through its own queue and the audit without a declaration yet.

test.use({ baseURL: 'http://127.0.0.1:8693' });
test.describe.configure({ mode: 'serial' });

const EVENTS = path.resolve(__dirname, '../../../../../target/e2e-events');

function main(page: Page) {
  return page.getByRole('main');
}

async function openStockEvents(page: Page) {
  await page.goto('/#/contract-channels');
  await main(page).getByRole('link', { name: 'stock.events', exact: true }).click();
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('stock.events');
}

test('die Vertragskanäle zeigen Adresse, Sender und Empfänger', async ({ page }) => {
  await page.goto('/#/contract-channels');

  await expect(main(page).getByRole('heading', { level: 1 })).toHaveText('Vertragskanäle');
  const row = main(page).getByRole('row', { name: /Stock events/ });
  await expect(row).toContainText('stock.events');
  await expect(row).toContainText('stock');
  await expect(row).toContainText('warehouse');
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);
});

test('ein Vertragskanal nennt Nachrichten, den Kanal im Code und die Queue des Empfängers', async ({ page }) => {
  await openStockEvents(page);

  await expect(main(page)).toContainText('StockChanged');
  const senders = main(page).locator('section', { has: page.getByRole('heading', { name: 'Sender', exact: true }) });
  await expect(senders).toContainText('stock');
  await expect(senders).toContainText('stock.events.address');
  const receivers = main(page).locator('section', { has: page.getByRole('heading', { name: 'Empfänger', exact: true }) });
  await expect(receivers).toContainText('warehouse');
  // the diagram in its frame is a document of its own, the generated diagram page
  expect((await new AxeBuilder({ page }).include('main').exclude('iframe').analyze()).violations).toEqual([]);
});

test('die Kanäle einer Anwendung zeigen Schlüssel, Werte und den Vertragskanal', async ({ page }) => {
  await page.goto('/#/app/stock/channels');

  await expect(main(page).getByRole('heading', { level: 1 })).toHaveText('Kanäle und Verträge');
  await expect(main(page)).toContainText('stock.events.address');
  await expect(main(page)).toContainText('stock.events');
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);
});

test('die Suche nennt Vertragskanäle und Nachrichten als eigene Arten und führt zum Vertragskanal', async ({ page }) => {
  await page.goto('/#/system');
  await page.keyboard.press('Control+K');
  await page.keyboard.type('StockChanged');
  const messages = page.getByRole('group', { name: 'Nachrichten der Verträge' });
  const message = messages.getByRole('option', { name: /^StockChanged/ });
  await expect(message).toBeVisible();
  await message.dispatchEvent('mousedown');
  await expect(page).toHaveURL(/\/contract-channel\//);
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('stock.events');

  await page.getByRole('combobox', { name: 'Suchen' }).fill('stock.events');
  await expect(page.getByRole('group', { name: 'Vertragskanäle' }).getByRole('option').first())
    .toBeVisible();
});

test('„Beheben …“ schreibt den Empfang eines externen Systems mit Queue in die Workspace-Datei', async ({ page }) => {
  await openStockEvents(page);
  const fix = main(page).locator('section', { has: page.getByRole('heading', { name: /^Beheben: externes System/ }) });
  await expect(fix.getByRole('button', { name: 'In die Workspace-Datei schreiben' })).toBeDisabled();

  await fix.getByLabel('Externes System').selectOption('audit');
  await fix.getByLabel('Richtung').selectOption('receives');
  await fix.getByLabel('Queue (optional)').fill('audit');
  await fix.getByRole('button', { name: 'In die Workspace-Datei schreiben' }).click();

  await expect.poll(() => readFileSync(path.join(EVENTS, 'dddlens-workspace.yaml'), 'utf8'))
    .toMatch(/name: audit[\s\S]*receives:[\s\S]*contract: [^\n]*stock\.events[^\n]*subscription: audit/);
  await expect(fix.getByRole('alert')).toHaveCount(0);
});
