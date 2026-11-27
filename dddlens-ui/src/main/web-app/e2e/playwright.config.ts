import { defineConfig, devices } from '@playwright/test';

/** The probes of the stages (spec 028, FR-084): the UI as the user operates it, against the packaged jar. */
export default defineConfig({
  testDir: '.',
  testMatch: '**/*.spec.ts',
  globalTeardown: './teardown.mjs',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list'], ['html', { open: 'never', outputFolder: '../../../../target/e2e-report' }]],
  outputDir: '../../../../target/e2e-results',
  timeout: 30_000,
  use: {
    baseURL: 'http://127.0.0.1:8698',
    locale: 'de-DE',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 1000 } } }],
  webServer: [
    { command: 'node serve.mjs workspace 8698', url: 'http://127.0.0.1:8698/api/query/status', timeout: 180_000, reuseExistingServer: false, stdout: 'ignore' },
    { command: 'node serve.mjs edit 8697', url: 'http://127.0.0.1:8697/api/query/status', timeout: 180_000, reuseExistingServer: false, stdout: 'ignore' },
    { command: 'node serve.mjs history 8696', url: 'http://127.0.0.1:8696/api/query/status', timeout: 240_000, reuseExistingServer: false, stdout: 'ignore' },
    { command: 'node serve.mjs wizard 8695', url: 'http://127.0.0.1:8695/api/query/status', timeout: 60_000, reuseExistingServer: false, stdout: 'ignore' },
    { command: 'node serve.mjs empty 8699', url: 'http://127.0.0.1:8699/api/query/status', timeout: 60_000, reuseExistingServer: false, stdout: 'ignore' },
  ],
});
