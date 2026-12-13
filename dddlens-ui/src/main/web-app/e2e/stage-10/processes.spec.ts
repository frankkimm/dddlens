import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';

// Probe of the views of BPMN processes: the list of an application, the page of a process with the drawing as
// modelled (shipping) or, for a file without drawing, the note and the list (invoicing), the selection of an element with its lines in the model and in the code, the step page with the chain
// into use case, port and adapter, the switch between versions, the process map of the system, the search and the
// form that adds a model source to the workspace file. The workspace comes from serve.mjs processes.

test.use({ baseURL: 'http://127.0.0.1:8692' });
test.describe.configure({ mode: 'serial' });

const PROCESSES = path.resolve(__dirname, '../../../../../target/e2e-processes');

function main(page: Page) {
  return page.getByRole('main');
}

/** The drawing of bpmn-js: an element of the model by its identifier. */
function shape(page: Page, id: string) {
  return main(page).locator(`g.djs-element[data-element-id="${id}"]`);
}

test('die Prozessliste nennt Fassungen, Bereitstellung und gebundene Schritte', async ({ page }) => {
  await page.goto('/#/app/invoicing/processes');

  await expect(main(page).getByRole('heading', { level: 1 })).toHaveText('Prozesse');
  const row = main(page).getByRole('row', { name: /Invoicing/ });
  await expect(row).toBeVisible();
  await expect(row.getByRole('link', { name: 'Invoicing' })).toBeVisible();
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);
});

test('die Prozessseite zeichnet das Modell und markiert Schritte mit Ausführer', async ({ page }) => {
  await page.goto('/#/app/shipping/processes');
  await main(page).getByRole('link', { name: 'Shipping' }).click();

  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('Shipping');
  await expect(shape(page, 'Task_pick')).toBeVisible();
  await expect(shape(page, 'Task_pick')).toHaveClass(/dl-bound/);
  await expect(main(page).getByRole('row', { name: /Pick goods/ })).toContainText('ShippingWorkers');
  // the drawing is a picture of its own; its labels are the names of the model
  expect((await new AxeBuilder({ page }).include('main').exclude('.djs-container').analyze()).violations).toEqual([]);
});

test('ein Klick auf einen Schritt mit Code führt zur Schrittseite, auf ein anderes Element wählt es', async ({ page }) => {
  await page.goto('/#/app/shipping/process/shipping');
  await shape(page, 'Task_pick').click();
  await expect(page).toHaveURL(/\/process\/shipping\/step\/Task_pick/);
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('Pick goods');

  await page.goto('/#/app/shipping/process/shipping');
  await shape(page, 'Start_ordered').click();
  await expect(page).toHaveURL(/\/process\/shipping\/element\/Start_ordered/);
  await expect(shape(page, 'Start_ordered')).toHaveClass(/dl-selected/);
  const selection = main(page).locator('section', { has: page.getByRole('heading', { level: 2, name: /Order ready/ }) });
  // the element in the text of the model, its line marked
  await expect(selection.locator('pre.code .line.mark')).toContainText('Start_ordered');
});

test('ohne Zeichnung in der Datei nennt die Seite den Grund und führt über die Liste zum Schritt', async ({ page }) => {
  await page.goto('/#/app/invoicing/process/invoicing');

  await expect(main(page)).toContainText('keine Zeichnung (BPMNDI)');
  await expect(main(page).locator('.djs-container')).toHaveCount(0);
  await main(page).getByRole('link', { name: 'Book invoice' }).click();
  await expect(page).toHaveURL(/\/process\/invoicing\/element\/Task_book/);
  const selection = main(page).locator('section', { has: page.getByRole('heading', { level: 2, name: /Book invoice/ }) });
  await expect(selection.locator('pre.code .line.mark')).toContainText('Task_book');
  await expect(selection.getByRole('link', { name: /BookInvoiceStep/ }).first()).toBeVisible();
  await selection.getByRole('link', { name: /Schrittseite/ }).click();
  await expect(page).toHaveURL(/\/process\/invoicing\/step\/Task_book/);
});

test('eine Call Activity führt zum aufgerufenen Prozess in der anderen Anwendung', async ({ page }) => {
  await page.goto('/#/app/ordering/process/ordering/element/Call_payment');

  const selection = main(page).locator('section', { has: page.getByRole('heading', { level: 2, name: /Collect payment/ }) });
  await expect(selection).toContainText('Ruft auf');
  await selection.getByRole('link', { name: 'payment', exact: true }).click();
  await expect(page).toHaveURL(/\/app\/payments\/process\/payment/);
});

test('die Schrittseite führt mit je einem Klick vom Ausführer über Port und Adapter weiter', async ({ page }) => {
  await page.goto('/#/app/invoicing/process/invoicing/step/Task_book');

  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('Book invoice');
  await expect(main(page)).toContainText('invoice.book');
  const chain = main(page).locator('section', { has: page.getByRole('heading', { level: 2, name: /Was der Schritt auslöst/ }) });
  await expect(chain.getByRole('link', { name: /LedgerPort/ })).toBeVisible();
  await expect(chain.getByRole('link', { name: /LedgerAdapter/ })).toBeVisible();
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);

  await chain.getByRole('link', { name: /LedgerAdapter/ }).click();
  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('LedgerAdapter');
});

test('ein Schritt nennt das System, das sein Code aufruft, mit dem Client, auch in der Suche', async ({ page }) => {
  await page.goto('/#/app/invoicing/process/invoicing/element/Task_book');

  const selection = main(page).locator('section', { has: page.getByRole('heading', { level: 2, name: /Book invoice/ }) });
  await expect(selection).toContainText('Ruft auf: ledger');
  await expect(selection.getByRole('link', { name: 'LedgerClient' })).toBeVisible();
  await expect(main(page).getByRole('row', { name: /Book invoice/ })).toContainText('Ruft auf: ledger');

  await page.goto('/#/app/invoicing/process/invoicing/step/Task_book');
  await expect(main(page)).toContainText('Ruft auf: ledger');
  await main(page).getByRole('link', { name: 'ledger', exact: true }).first().click();
  await expect(page).toHaveURL(/ledger/);

  await page.goto('/#/app/invoicing/process/invoicing');
  await page.keyboard.press('Control+K');
  await page.getByRole('combobox', { name: 'Suchen' }).fill('Book invoice');
  await expect(page.getByRole('group', { name: 'Prozesselemente' }).getByRole('option', { name: /Book invoice/ }))
    .toContainText('→ ledger');
});

test('der Umschalter wechselt zwischen den Fassungen eines Prozesses', async ({ page }) => {
  await page.goto('/#/app/returns/process/returns');

  await expect(main(page).getByRole('row', { name: /Inspect goods/ })).toBeVisible();
  await expect(main(page).getByRole('row', { name: /Recycle damaged goods/ })).toHaveCount(0);
  await main(page).getByRole('link', { name: /returns-recycling/ }).click();

  await expect(page).toHaveURL(/\/process\/returns@2/);
  await expect(main(page).getByRole('row', { name: /Recycle damaged goods/ })).toBeVisible();
});

test('die Prozesslandkarte zeigt die Prozesse je Anwendung und den gestarteten Prozess', async ({ page }) => {
  await page.goto('/#/system');
  const navigation = page.getByRole('navigation', { name: 'Anwendungen' });
  await expect(navigation).toContainText('Systemsichten');
  await navigation.getByRole('link', { name: 'Prozesslandkarte' }).click();

  await expect(main(page).getByRole('heading', { level: 1 })).toHaveText('Prozesslandkarte');
  const ordering = main(page).getByRole('row', { name: /Ordering/ });
  await expect(ordering).toContainText('ordering');
  await expect(ordering).toContainText('Payment');
  await expect(main(page).getByRole('row', { name: /Invoicing/ })).toContainText('invoicing');
  // the step Book invoice calls the ledger, a partner system
  await expect(main(page).getByRole('row', { name: /Invoicing/ })).toContainText('ledger');
  // the graph is a picture of its own
  expect((await new AxeBuilder({ page }).include('main').exclude('svg').analyze()).violations).toEqual([]);
});

test('die Suche findet Prozesse, Schritte und Auftragstypen und führt zur Schrittseite', async ({ page }) => {
  await page.goto('/#/system');
  await page.keyboard.press('Control+K');
  await page.keyboard.type('Book invoice');
  const step = page.getByRole('group', { name: 'Prozesselemente' }).getByRole('option', { name: /Book invoice/ });
  await expect(step).toBeVisible();
  // each hit of a process names what it is next to its name, a step also the kind of its element
  await expect(step).toContainText('Prozesselement: service-task');
  await step.dispatchEvent('mousedown');
  await expect(page).toHaveURL(/\/process\/invoicing\/step\/Task_book/);

  await page.keyboard.press('Control+K');
  await page.getByRole('combobox', { name: 'Suchen' }).fill('invoice.book');
  await expect(page.getByRole('group', { name: 'Auftragstypen' }).getByRole('option').first()).toContainText('Auftragstyp');
});

test('„Modellquelle hinzufügen“ trägt einen Ordner in die Workspace-Datei ein', async ({ page }) => {
  await page.goto('/#/app/ordering/processes');
  const form = main(page).locator('section', { has: page.getByRole('heading', { level: 2, name: 'Modellquelle hinzufügen' }) });
  await form.getByLabel('Ordner oder Datei').fill('../models');
  await form.getByRole('button', { name: 'Modellquelle hinzufügen' }).click();

  await expect(form.getByRole('status')).toContainText('models');
  const workspace = readFileSync(path.join(PROCESSES, 'dddlens-workspace.yaml'), 'utf8');
  expect(workspace).toContain('../models');
});

test('„Kanal zuordnen …“ trägt den Kanal einer Nachricht in die Konfiguration ein', async ({ page }) => {
  await page.goto('/#/app/payments/process/payment');
  const messages = main(page).locator('section', { has: page.getByRole('heading', { level: 2, name: 'Nachrichten' }) });
  const refunded = messages.getByRole('row', { name: /payment\.refunded/ });
  await refunded.getByRole('button', { name: 'Kanal zuordnen …' }).click();
  await refunded.getByLabel('Kanal der Anwendung').fill('payments.refunded');
  await refunded.getByRole('button', { name: 'Zuordnen' }).click();

  await expect(messages.getByRole('status')).toContainText('payments.refunded');
  const configuration = readFileSync(path.join(PROCESSES, 'payments.yaml'), 'utf8');
  expect(configuration).toContain('payment.refunded');
  expect(configuration).toContain('payments.refunded');
});

for (const scheme of ['light', 'dark'] as const) {
  test(`Prozessseite und Prozesslandkarte erfüllen WCAG 2.1 AA (${scheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    await page.goto('/#/app/shipping/process/shipping');
    await expect(shape(page, 'Task_pick')).toBeVisible();
    expect((await new AxeBuilder({ page }).include('main').exclude('.djs-container').analyze()).violations).toEqual([]);

    await page.goto('/#/processes');
    await expect(main(page).getByRole('heading', { level: 1 })).toHaveText('Prozesslandkarte');
    await expect(main(page).locator('dl-graph svg').first()).toBeAttached();
    expect((await new AxeBuilder({ page }).include('main').exclude('svg').analyze()).violations).toEqual([]);
  });
}
