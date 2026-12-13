import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { existsSync, mkdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';

// Probe of the central folder in the settings: the server of serve.mjs deployment runs with a central folder of its
// own below target, so clearing the cache and writing start scripts touch nothing of the user. The section shows the
// folder, the size of the caches, the Maven repository and the line for the PATH, in the light and the dark appearance.

const homeFolder = path.resolve(__dirname, '../../../../../target/e2e-home');

test.use({ baseURL: 'http://127.0.0.1:8691' });
test.describe.configure({ mode: 'serial' });

function section(page: Page) {
  return page.getByRole('region', { name: 'Dieser Rechner: zentrales Verzeichnis' });
}

for (const scheme of ['light', 'dark'] as const) {
  test(`die Einstellungen zeigen das zentrale Verzeichnis und leeren seinen Cache (${scheme})`, async ({ page }) => {
    mkdirSync(path.join(homeFolder, 'cache', 'probe'), { recursive: true });
    writeFileSync(path.join(homeFolder, 'cache', 'probe', 'image.svg'), 'x'.repeat(2048));
    await page.emulateMedia({ colorScheme: scheme });
    await page.goto('/#/settings');

    const machine = section(page);
    await expect(machine).toBeVisible();
    await expect(machine).toContainText('aus der System-Property dddlens.home');
    await expect(machine).toContainText('e2e-home');
    await expect(machine.getByTestId('cache-size')).not.toHaveText('0 B');
    await expect(machine.getByRole('textbox', { name: /Lokales Maven-Repository/ })).toBeVisible();
    expect((await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
      .include('#machine-folder').analyze()).violations).toEqual([]);

    await machine.getByRole('button', { name: 'Cache leeren' }).click();
    await expect(machine.getByRole('status')).toContainText('Cache geleert');
    await expect(machine.getByTestId('cache-size')).toHaveText('0 B');
    expect(existsSync(path.join(homeFolder, 'cache', 'probe'))).toBe(false);
  });
}

test('Startskripte einrichten nennt den Ordner und die Zeile für den PATH, ohne ihn zu ändern', async ({ page }) => {
  await page.goto('/#/settings');
  const machine = section(page);

  await machine.getByRole('button', { name: 'Startskripte einrichten' }).click();

  await expect(machine.getByRole('status')).toContainText('dddlens-ui');
  await expect(machine.getByTestId('path-hint')).toContainText(path.join('e2e-home', 'bin'));
  expect(existsSync(path.join(homeFolder, 'bin', 'dddlens-ui.cmd'))).toBe(true);
});
