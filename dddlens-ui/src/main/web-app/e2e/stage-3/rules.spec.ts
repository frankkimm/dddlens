import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import path from 'node:path';

// Probe of stage 3 (ui-konzept, section 10): pattern rules and parts with preview. The application "rules" is the
// shop with a rule that matches nothing and one that the rule for identities hides (serve.mjs edit).

test.use({ baseURL: 'http://127.0.0.1:8697' });
test.describe.configure({ mode: 'serial' });

const EDIT = path.resolve(__dirname, '../../../../../target/e2e-edit');
const VIEW = '/#/app/rules/rules';

function file(): string {
  return readFileSync(path.join(EDIT, 'rules.yaml'), 'utf8');
}

/** The lines of the new text that the old one does not have; fails if a line of the old one is missing. */
function added(before: string, after: string): string[] {
  const old = before.split('\n');
  const lines: string[] = [];
  for (const line of after.split('\n')) {
    if (old.length > 0 && old[0] === line) {
      old.shift();
    } else {
      lines.push(line);
    }
  }
  expect(old, 'lines removed').toEqual([]);
  return lines;
}

function panel(page: Page) {
  return page.getByRole('dialog');
}

function row(page: Page, id: string) {
  return page.getByRole('main').getByRole('row').filter({ has: page.getByText(id, { exact: true }) });
}

test('die Regeln stehen mit ihren Treffern da; ohne Treffer und verdeckte sind markiert', async ({ page }) => {
  await page.goto(VIEW);

  await expect(page.getByRole('main').getByRole('heading', { name: 'Regeln und Teile', level: 1 })).toBeVisible();
  await expect(row(page, 'nothing')).toContainText('ohne Treffer');
  await expect(row(page, 'hidden')).toContainText('verdeckt');
  await expect(row(page, 'identities')).not.toContainText('verdeckt');
  await expect(page.getByRole('main')).toContainText('Klasseneinträge');
  await expect(page.getByRole('main')).toContainText('Billing');
});

test('eine neue Regel mit Vorschau: Treffer, nicht greifend wegen Klasseneintrag, genau eine neue Zeile', async ({ page }) => {
  const before = file();
  await page.goto(VIEW);
  await page.getByRole('button', { name: 'Neue Regel …' }).click();

  await panel(page).getByLabel('Kennung').fill('ports');
  await panel(page).getByLabel('Package-Muster').fill('application.port.out');
  await panel(page).getByLabel('Art').selectOption('interface');
  await panel(page).getByLabel('Rolle', { exact: true }).selectOption('SECONDARY_PORT');

  await expect(panel(page)).toContainText('trifft 3 Typen', { timeout: 15_000 });
  await expect(panel(page)).toContainText('Klasseneintrag gilt vor');
  await expect(panel(page).locator('.diff .added'))
    .toContainText('{ id: ports, package: application.port.out, kind: interface, role: SECONDARY_PORT }');
  await panel(page).getByRole('button', { name: 'Speichern' }).click();

  await expect(page.getByRole('status')).toContainText('Übernommen', { timeout: 30_000 });
  expect(added(before, file())).toEqual(
    ['  - { id: ports, package: application.port.out, kind: interface, role: SECONDARY_PORT }']);
  await expect(row(page, 'ports')).toBeVisible();
});

test('eine Regel wird mit Vorschau gelöscht', async ({ page }) => {
  await page.goto(VIEW);
  await row(page, 'nothing').getByRole('button', { name: /Regel löschen/ }).click();

  await expect(panel(page)).toContainText('trifft 0 Typen', { timeout: 15_000 });
  await expect(panel(page).locator('.diff .removed')).toContainText('id: nothing');
  await panel(page).getByRole('button', { name: 'Speichern' }).click();

  await expect(page.getByRole('status')).toContainText('Übernommen', { timeout: 30_000 });
  expect(file()).not.toContain('id: nothing');
  await expect(row(page, 'nothing')).toHaveCount(0);
});

test('ein Teil wird umbenannt: die Vorschau nennt die Typen, die den Teil wechseln, die Beziehung folgt', async ({ page }) => {
  await page.goto(VIEW);
  await page.getByRole('main').getByRole('button', { name: 'Teil ändern Billing' }).click();
  const name = panel(page).getByLabel('Name');
  await expect(name).toHaveValue('Billing');
  await name.fill('Invoicing');

  await expect(panel(page)).toContainText('Billing → Invoicing', { timeout: 15_000 });
  await panel(page).getByRole('button', { name: 'Speichern' }).click();

  await expect(page.getByRole('status')).toContainText('Übernommen', { timeout: 30_000 });
  expect(file()).toContain('  - name: Invoicing\n');
  expect(file()).toContain('from: Invoicing');
});

test('eine Regel mit vorhandener Kennung wird abgelehnt', async ({ page }) => {
  await page.goto(VIEW);
  await page.getByRole('button', { name: 'Neue Regel …' }).click();
  await panel(page).getByLabel('Kennung').fill('values');
  await panel(page).getByLabel('Package-Muster').fill('domain');
  await panel(page).getByLabel('Rolle', { exact: true }).selectOption('ENTITY');

  await expect(panel(page).getByRole('alert')).toContainText('Kennung', { timeout: 15_000 });
  await expect(panel(page).getByRole('button', { name: 'Speichern' })).toBeDisabled();
});

for (const scheme of ['light', 'dark'] as const) {
  test(`Regeln und Teile sind barrierefrei, auch mit offenem Panel (${scheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: scheme });
    await page.goto(VIEW);
    await expect(page.getByRole('main').getByRole('heading', { level: 1 })).toBeVisible();
    const axe = () => new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze();
    const violations = (result: Awaited<ReturnType<typeof axe>>) => result.violations
      .map((violation) => `${violation.id}: ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`);

    expect(violations(await axe())).toEqual([]);
    await row(page, 'values').getByRole('button', { name: /Regel ändern/ }).click();
    await expect(panel(page)).toContainText('trifft', { timeout: 15_000 });
    expect(violations(await axe())).toEqual([]);
  });
}

test('der Reiter „Wirksam“ nennt Profil, Konventionen und Einträge, die entfallen können; barrierefrei', async ({ page }) => {
  await page.goto(VIEW);
  await page.getByRole('tab', { name: 'Wirksam' }).click();

  const main = page.getByRole('main');
  await expect(main.getByRole('heading', { name: 'Konventionen', exact: true })).toBeVisible({ timeout: 15_000 });
  await expect(main.getByRole('row').filter({ hasText: 'profileRules' })).toBeVisible();
  await expect(main.getByRole('row').filter({ hasText: 'technicalPackages' })).toBeVisible();
  await expect(main.getByRole('heading', { name: /Einträge, die entfallen können/ })).toBeVisible();
  await expect(main.getByRole('heading', { name: /Von den Konventionen ergänzt/ })).toBeVisible();
  await expect(page.getByRole('tab', { name: 'Wirksam' })).toHaveAttribute('aria-selected', 'true');

  const result = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze();
  expect(result.violations.map((violation) => violation.id)).toEqual([]);

  await page.getByRole('tab', { name: 'Datei' }).click();
  await expect(row(page, 'identities')).toBeVisible();
});

test('„Entfernen“ bei einem gedeckten Klasseneintrag öffnet „Beheben“ mit dem Entfernen und zeigt die Zeile, die geht', async ({ page }) => {
  await page.goto(VIEW);
  await page.getByRole('tab', { name: 'Wirksam' }).click();
  await page.getByRole('main').getByRole('button', { name: 'löschen … domain.Order', exact: true }).click();

  await expect(panel(page).getByRole('radio', { checked: true })).toHaveValue('remove', { timeout: 15_000 });
  await expect(panel(page)).toContainText('Order');
  await expect(panel(page)).toContainText('−');
  await page.keyboard.press('Escape');
  await expect(panel(page)).toBeHidden();
});
