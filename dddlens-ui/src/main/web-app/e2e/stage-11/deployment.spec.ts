import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';

// Probe of the operations view: the environment matrix, the tree of resources of an application in an environment
// with the source of a resource in its template, "Beheben …" for a workload of no application and the search. The
// workspace comes from serve.mjs deployment: order and shipping, delivered by Argo CD definitions with Helm charts
// from two Git repositories, and a definition of a product outside the workspace.

test.use({ baseURL: 'http://127.0.0.1:8691' });
test.describe.configure({ mode: 'serial' });

const DEPLOYMENT = path.resolve(__dirname, '../../../../../target/e2e-deployment');

function main(page: Page) {
  return page.getByRole('main');
}

test('die Umgebungsmatrix zeigt die Anwendungen je Umgebung', async ({ page }) => {
  await page.goto('/#/deployment');

  await expect(main(page).getByRole('heading', { level: 1 })).toHaveText('Betrieb');
  const order = main(page).getByRole('row', { name: /^order/ });
  // the application itself and one cell per environment
  await expect(order.getByRole('link')).toHaveCount(3);
  await expect(main(page).getByRole('row').filter({ has: page.getByRole('link', { name: 'shipping', exact: true }) })
    .first())
    .toContainText('shipping 0.3.0');
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);
});

test('die Prozesse in den Umgebungen zeigen die Version je Umgebung und führen zum Prozess', async ({ page }) => {
  await page.goto('/#/deployment');

  const processes = main(page).getByRole('region', { name: 'Prozesse in den Umgebungen' });
  const ordering = processes.getByRole('row', { name: /^Ordering/ });
  // the process, its application and one cell per environment, each leading to the tree
  await expect(ordering.getByRole('link')).toHaveCount(4);
  await expect(ordering.getByRole('link', { name: /order 1\.2\.0/ }).first()).toHaveAttribute('href', /deployment\/(test|prod)\/order/);
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);

  await ordering.getByRole('link', { name: 'Ordering' }).click();
  await expect(page).toHaveURL(/#\/app\/order\/process\/ordering$/);
});

test('ein deployter Prozess nennt die Umgebungen seiner Anwendung und führt zum Baum dort', async ({ page }) => {
  await page.goto('/#/app/shipping/process/shipping');

  const delivered = main(page).getByRole('table', { name: 'Ausgeliefert' });
  await expect(delivered.getByRole('row').nth(1)).toBeVisible();
  // the environment leads to the operations view, the chart of the delivery to its tree in that environment
  await expect(delivered.getByRole('link', { name: 'test', exact: true })).toHaveAttribute('href', /#\/deployment$/);
  await delivered.getByRole('link', { name: /· test$/ }).click();
  await expect(page).toHaveURL(/#\/deployment\/test\/shipping$/);

  await page.goto('/#/processes');
  await expect(main(page).getByRole('row', { name: /Shipping/ })).toContainText('test');
});

test('der Baum zeigt die Prozesse der Auslieferung als Karten', async ({ page }) => {
  await page.goto('/#/deployment/test/order');

  const tree = main(page).getByRole('region', { name: 'Ressourcen' });
  await tree.getByRole('button', { name: /^Process Ordering/ }).click();
  await main(page).getByRole('link', { name: 'Prozess öffnen' }).click();
  await expect(page).toHaveURL(/#\/app\/order\/process\/ordering$/);
});

test('der Baum zeigt die Ressourcen und die Quelle einer Ressource mit markierter Zeile', async ({ page }) => {
  await page.goto('/#/deployment/test/order');

  await expect(main(page).getByRole('heading', { level: 1 })).toContainText('order');
  const tree = main(page).getByRole('region', { name: 'Ressourcen' });
  await tree.getByRole('button', { name: /^Deployment order-test/ }).click();
  const detail = main(page).getByRole('region', { name: 'Ressource', exact: true });
  await expect(detail).toContainText('templates/deployment.yaml');
  await detail.getByRole('button', { name: 'Code anzeigen' }).click();
  const code = detail.locator('pre.code');
  await expect(code).toContainText('kind: Deployment');
  // the marked line names the kind of the resource in its template
  await expect(detail.locator('.line.mark')).toContainText('kind: Deployment');
  await detail.getByText('Manifest (Werte von Secrets verdeckt)').click();
  await expect(detail.locator('pre.yaml')).toContainText('name: order-test');
  // the page and drawings of the last full run show the same tree
  await expect(page.getByRole('link', { name: 'deployment-test-order.html' })).toBeVisible();
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);

  // the environment changes, the page stays on its tab
  await main(page).getByRole('link', { name: 'prod', exact: true }).click();
  await expect(page).toHaveURL(/#\/deployment\/prod\/order$/);
});

test('„Beheben …“ nennt das Image eines Workloads ohne Anwendung in der Workspace-Datei', async ({ page }) => {
  await page.goto('/#/deployment');
  const finding = main(page).getByRole('row').filter({ hasText: 'belongs to no application' }).first();
  await finding.getByRole('button', { name: 'Beheben …' }).click();

  await main(page).getByLabel('Anwendung').selectOption('shipping');
  await main(page).getByLabel('Image').fill('example/catalog-probe');
  await main(page).getByRole('button', { name: 'Zuordnen' }).click();

  await expect(main(page).getByRole('status')).toContainText('example/catalog-probe');
  expect(readFileSync(path.join(DEPLOYMENT, 'dddlens-workspace.yaml'), 'utf8')).toContain('example/catalog-probe');
});

test('die Suche findet Ressourcen und Values-Dateien, nennt ihre Art und springt in den Baum', async ({ page }) => {
  await page.goto('/#/system');
  await page.keyboard.press('Control+K');
  await page.keyboard.type('values-order');
  const values = page.getByRole('group', { name: 'Values-Dateien' }).getByRole('option').first();
  await expect(values).toBeVisible();
  // each hit names what it is next to its name, a resource also its kind of Kubernetes
  await expect(values).toContainText('Values-Datei · order');

  await page.getByRole('combobox', { name: 'Suchen' }).fill('Deployment order-test');
  const resource = page.getByRole('group', { name: 'Ressourcen' }).getByRole('option').first();
  await expect(resource).toBeVisible();
  await expect(resource).toContainText('Ressource: Deployment');
  await resource.dispatchEvent('mousedown');
  await expect(page).toHaveURL(/#\/deployment\/[^/]+\/order/);
});

test('der Tab „Eigenschaften je Umgebung“ zeigt den Wert und seinen Weg aus den Values', async ({ page }) => {
  await page.goto('/#/app/shipping/properties');

  // the former address leads to the tab of the first environment the application is delivered to
  await expect(page).toHaveURL(/#\/deployment\/test\/shipping\/properties$/);
  const table = main(page).getByRole('region', { name: 'Eigenschaften je Umgebung' });
  const row = table.getByRole('row').filter({ hasText: 'shipments.queue' });
  await expect(row).toContainText('shipments-test');
  await expect(row).toContainText('SHIPMENTS_QUEUE ← ConfigMap/shipping queue');
  await row.getByRole('button', { name: 'shipments.queue' }).click();
  const flow = main(page).getByRole('list', { name: 'Fluss des Werts' });
  await expect(flow).toContainText('charts/shipping/values.yaml:2');
  await expect(flow).toContainText('ConfigMap/shipping queue');
  await expect(flow).toContainText('application.yaml:13');
  // the line of the configuration file leads to its page on the Git host at the analysed commit, the file of the
  // analysed module, not the one of the same name in tools/
  await expect(flow).not.toContainText('tools/src/main/resources/application.yaml');
  await expect(flow.getByRole('link', { name: 'src/main/resources/application.yaml:13', exact: true })).toHaveAttribute('href',
    /^https:\/\/github\.com\/example\/shipping\/blob\/[0-9a-f]{40}\/src\/main\/resources\/application\.yaml#L13$/);
  // the entries of the templates of the chart the value passes
  await expect(flow).toContainText('Template');
  await expect(flow).toContainText(/charts\/shipping\/templates\/[^:]+\.yaml:\d+/);
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);

  // also the keys the code reads: with the place in the code, the default of the code, a value from the environment
  await expect(table.getByRole('columnheader', { name: 'Liest' })).toBeVisible();
  // the open row is followed by its flow, which names the key as well
  await expect(row.first()).toContainText('NotificationsAdapter');
  const timeout = table.getByRole('row').filter({ hasText: 'carrier.timeout' });
  await expect(timeout).toContainText('5s');
  await expect(timeout).toContainText('Default im Code');
  // the class of the reader is no type of the model: its name stands as text, not as a link to a missing page
  await expect(timeout.locator('.readers')).toContainText('CarrierClient.timeout');
  await expect(timeout.getByRole('link', { name: 'CarrierClient.timeout', exact: true })).toHaveCount(0);
  // the place in the code leads to its line on the Git host
  await expect(timeout.getByRole('link', { name: 'Quelle von CarrierClient.timeout' })).toHaveAttribute('href',
    /^https:\/\/github\.com\/example\/shipping\/blob\/[0-9a-f]{40}\/src\/main\/java\/.+\/CarrierClient\.java#L\d+$/);
  const url = table.getByRole('row').filter({ hasText: 'carrier.url' });
  await expect(url).toContainText('https://carrier.example.com');
  await expect(url).toContainText('CARRIER_URL');
  await expect(table.getByRole('row').filter({ hasText: 'shipping.attempts' })).toContainText('3');
  await expect(table.getByRole('row').filter({ hasText: 'tracking.endpoint' })).toContainText('Default im Code');

  // the search finds a property and leads to the tab
  await page.goto('/#/search?q=carrier.timeout');
  await expect(main(page)).toContainText('Eigenschaft · shipping');
  await main(page).getByRole('link', { name: /carrier\.timeout/ }).first().click();
  await expect(page).toHaveURL(/#\/deployment\/[^/]+\/shipping\/properties$/);

  // the channels of the application show the value per environment
  await page.goto('/#/app/shipping/channels');
  await expect(main(page).getByRole('table')).toContainText('test: shipments-test');
});

test('der Tab „Erreichbarkeit“ zeigt die Zugänge von außen und offene Verwaltungsendpunkte', async ({ page }) => {
  await page.goto('/#/deployment/test/order/reachability');

  const table = main(page).getByRole('region', { name: 'Erreichbarkeit' });
  const test = table.getByRole('row').filter({ hasText: 'Ingress/order-test' });
  await expect(test.filter({ hasText: '/orders' })).toContainText('shop.example.com');
  await expect(test.filter({ hasText: '/orders' })).toContainText('GET /orders/{id}');
  await expect(test.filter({ hasText: '/q/' })).toContainText('Verwaltungsendpunkte offen');
  await expect(main(page)).toContainText('DDDLENS-172');
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);

  // an operation leads to its interface, the operation marked and focused
  await test.filter({ hasText: '/orders' }).getByRole('link', { name: 'GET /orders/{id}' }).click();
  await expect(page).toHaveURL(/#\/app\/order\/interface\/[^/]+\/op\//);
  const marked = main(page).locator('tr[aria-current="true"]');
  await expect(marked).toHaveCount(1);
  await expect(marked).toContainText('/orders/{id}');
  await expect(marked).toBeFocused();
  await page.keyboard.press('Tab');
  await expect(marked).not.toBeFocused();
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);

  // the search finds the endpoint with its method and leads to the same place
  await page.goto('/#/search?q=' + encodeURIComponent('/orders/{id}'));
  const endpoint = main(page).getByRole('link', { name: /GET \/orders\/\{id\}/ }).first();
  await expect(main(page)).toContainText('Operation: GET · order');
  await endpoint.click();
  await expect(main(page).locator('tr[aria-current="true"]')).toBeFocused();

  // the system marks the application as reachable from outside
  await page.goto('/#/system');
  await expect(main(page).getByRole('link', { name: /order/ }).filter({ hasText: 'von außen erreichbar' }))
    .toHaveCount(1);
});

test('die Systemsicht zeigt die Befunde des Systems, die zur Auslieferung zugeklappt', async ({ page }) => {
  await page.goto('/#/system');

  const findings = main(page).locator('section[aria-labelledby="system-findings"]');
  await expect(findings.getByRole('heading', { name: 'Befunde' })).toBeVisible();
  const group = findings.locator('details.delivery');
  await expect(group).not.toHaveAttribute('open', /.*/);
  await expect(group.locator('summary')).toContainText('Befunde zu Auslieferung und Katalog');
  await group.locator('summary').click();
  await expect(group.getByRole('row').filter({ hasText: 'permission-without-call' }).first()).toBeVisible();
  await expect(group.getByRole('link', { name: 'Betrieb' })).toHaveAttribute('href', /deployment/);
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);
});

test('die Systemsicht zeigt Netz und Mesh an den Verbindungen', async ({ page }) => {
  await page.goto('/#/system');

  const table = main(page).getByRole('region', { name: 'Netz und Mesh' });
  await expect(table.getByRole('row').filter({ hasText: 'VirtualService/order-prod-payment' }))
    .toContainText('3 retries, timeout 5s');
  await expect(table.getByRole('row').filter({ hasText: 'NetworkPolicy/order-test' })).toContainText('Netzregel');
  await expect(main(page)).toContainText('DDDLENS-174');
  await expect(main(page).locator('.edge-mesh').filter({ hasText: 'prod: 3 retries, timeout 5s' })).toHaveCount(1);
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);
});

test('die Matrix gruppiert nach Produktsystem, der Reiter „Vergleichen“ zeigt die Unterschiede zweier Umgebungen',
  async ({ page }) => {
    await page.goto('/#/deployment');
    await expect(main(page).getByRole('rowheader', { name: 'shop', exact: true })).toBeVisible();

    await page.goto('/#/deployment/test/order/compare');
    const table = main(page).getByRole('region', { name: 'Vergleichen' });
    await expect(table.getByRole('row').filter({ hasText: 'Chart' }).first()).toBeVisible();
    await expect(main(page).getByLabel('Vergleichen mit')).toHaveValue('prod');
    expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);

    await page.goto('/#/app/order');
    await expect(main(page)).toContainText('team-orders');
  });

// Every view of the operations view meets WCAG 2.1 AA in the light and the dark appearance; a screenshot of each lies
// in target/e2e-screens for looking at the appearance.
const VIEWS = [
  { name: 'matrix', path: '/#/deployment' },
  { name: 'tree', path: '/#/deployment/test/order' },
  { name: 'properties', path: '/#/deployment/test/shipping/properties' },
  { name: 'reachability', path: '/#/deployment/test/order/reachability' },
  { name: 'compare', path: '/#/deployment/test/order/compare' },
  { name: 'system', path: '/#/system' },
];
const SCREENS = path.resolve(__dirname, '../../../../../target/e2e-screens');

for (const scheme of ['light', 'dark'] as const) {
  for (const view of VIEWS) {
    test(`${view.path} ist barrierefrei (${scheme})`, async ({ page }) => {
      await page.emulateMedia({ colorScheme: scheme });
      await page.goto(view.path);
      await expect(main(page).getByRole('heading', { level: 1 })).toBeVisible();
      await expect(page.locator('[aria-busy="true"]')).toHaveCount(0);
      await page.screenshot({ path: path.join(SCREENS, `deployment-${view.name}-${scheme}.png`), fullPage: true });

      const result = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
        .include('main').exclude('iframe').analyze();

      expect(result.violations.map((violation) => `${violation.id}: ${violation.nodes.map((node) => node.target.join(' '))
        .join(', ')}`)).toEqual([]);
    });
  }
}

// A chart whose dependency is not in its folder charts/: the tree and the list of findings say that its resources are
// missing and how to include them, readable in the light and the dark appearance.
for (const scheme of ['light', 'dark'] as const) {
  test(`ein fehlendes Unter-Chart ist im Baum und in den Befunden erklärt (${scheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    await page.goto('/#/deployment/test/shipping');

    const note = main(page).getByRole('note').filter({ hasText: 'Unter-Chart fehlt' });
    await expect(note).toBeVisible();
    await expect(note).toContainText('postgresql 12.1.0');
    await expect(note).toContainText('helm dependency build');
    await expect(main(page).getByRole('region', { name: 'Ressourcen' })
      .getByRole('button', { name: /^Chart shipping/ })).toContainText('chart-dependency-missing');
    expect((await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).include('main')
      .analyze()).violations).toEqual([]);

    await page.goto('/#/deployment');
    const finding = main(page).getByRole('row').filter({ hasText: 'DDDLENS-181' });
    await expect(finding).toContainText('postgresql 12.1.0');
    await expect(finding.locator('.note')).toHaveText(/helm dependency build.*Unter-Charts mit/);
    expect((await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).include('main')
      .analyze()).violations).toEqual([]);
  });
}

// Fetching the dependency charts on demand: the answer of the server is stubbed, so that the probe stays offline.
for (const scheme of ['light', 'dark'] as const) {
  test(`„Unter-Charts nachladen“ nennt den Grund eines Fehlschlags und bietet nach Erfolg den neuen Lauf (${scheme})`,
    async ({ page }) => {
      await page.emulateMedia({ colorScheme: scheme });
      const asked: unknown[] = [];
      let outcome = 'UNAUTHORIZED';
      await page.route('**/api/command/deployment/charts/dependencies', async (route) => {
        asked.push(route.request().postDataJSON());
        await route.fulfill({ json: { outcome, message: outcome === 'BUILT' ? '' : '401 Unauthorized' } });
      });
      await page.goto('/#/deployment/test/shipping');
      const note = main(page).getByRole('note').filter({ hasText: 'Unter-Chart fehlt' });

      await note.getByRole('button', { name: 'Unter-Charts nachladen' }).click();
      const status = note.getByRole('status');
      await expect(status).toContainText('verlangt eine Anmeldung');
      await expect(status).toContainText('401 Unauthorized');
      expect(asked[0]).toMatchObject({ path: 'charts/shipping' });
      expect((await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).include('main')
        .analyze()).violations).toEqual([]);

      outcome = 'BUILT';
      await note.getByRole('button', { name: 'Unter-Charts nachladen' }).focus();
      await page.keyboard.press('Enter');
      await expect(status).toContainText(/Unter-Charts von shipping( \S+)? geladen/);
      await expect(status.getByRole('button', { name: 'Neu laufen lassen' })).toBeVisible();
      expect((await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).include('main')
        .analyze()).violations).toEqual([]);
    });
}

test('die Einstellungen zeigen den Schalter für das Nachladen von Unter-Charts', async ({ page }) => {
  await page.goto('/#/settings');
  await expect(main(page).getByRole('checkbox', { name: /Fehlende Unter-Charts bei Läufen nachladen/ }))
    .not.toBeChecked();
});

test('ein Chart in der Suche nennt seinen Namen und seine Art', async ({ page }) => {
  await page.goto('/#/system');
  await page.keyboard.press('Control+K');
  await page.keyboard.type('order');
  const chart = page.getByRole('group', { name: 'Charts' }).getByRole('option').first();
  await expect(chart).toBeVisible();
  await expect(chart).toContainText(/order \S+ · /);
  await expect(chart).toContainText('Chart · order');
  await expect(chart).not.toContainText(/^\s*· /);
});

test('der Katalog liest eine Datei über die Web-Adresse eines Repositorys und zeigt die Links', async ({ page }) => {
  await page.goto('/#/deployment');

  // the interface comes from the repository named by the web address of its file; the column shows the links
  const catalog = main(page).getByRole('region', { name: 'Katalog' });
  await expect(catalog.getByRole('columnheader', { name: 'Links' })).toBeVisible();
  await expect(catalog.getByRole('row', { name: /payments-api/ })).toContainText('apis.yaml');
  await expect(catalog.getByRole('row', { name: /^Shop/ }).getByRole('link', { name: 'Shop board' }))
    .toHaveAttribute('href', 'https://docs.example.com/shop');
  expect((await new AxeBuilder({ page }).include('main').analyze()).violations).toEqual([]);

  // the card of an application: its links and those of its product system and business area
  await page.goto('/#/app/order');
  const card = main(page).getByRole('region', { name: 'Katalog' });
  await expect(card.getByRole('link', { name: 'Handbook', exact: true })).toHaveAttribute('href',
    'https://docs.example.com/order');
  await expect(card.getByRole('link', { name: 'Shop board' })).toHaveAttribute('href', 'https://docs.example.com/shop');
  await expect(card.getByRole('link', { name: 'Sales handbook' })).toHaveAttribute('href',
    'https://docs.example.com/sales');
  await expect(card).toContainText('Links des Produktsystems');
  // the product system by its title, not by its name
  await expect(card.locator('dd').filter({ hasText: /^Shop$/ })).toHaveCount(1);
  await expect(card).toContainText('Links der Domäne');
});
