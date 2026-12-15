import { defineConfig, devices } from '@playwright/test';

/**
 * The probes of the stages (spec 028, FR-084): the UI as the user operates it, against the packaged jar. Stages and
 * ports are listed in README.md; stage 11 (deployment, port 8691) is reserved.
 */
export default defineConfig({
  testDir: '.',
  testMatch: '**/*.spec.ts',
  globalTeardown: './teardown.mjs',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list'], ['html', { open: 'never', outputFolder: '../../../../target/e2e-report' }]],
  outputDir: '../../../../target/e2e-results',
  // Many steps wait for work of the server (a quick run, a save, views assembled anew); on a busy machine, e.g. in
  // publish.sh next to other work, that takes longer than the default 5 s of an expectation.
  timeout: 60_000,
  expect: { timeout: 15_000 },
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
    { command: 'node serve.mjs frontend 8694', url: 'http://127.0.0.1:8694/api/query/status', timeout: 240_000, reuseExistingServer: false, stdout: 'ignore' },
    { command: 'node serve.mjs events 8693', url: 'http://127.0.0.1:8693/api/query/status', timeout: 180_000, reuseExistingServer: false, stdout: 'ignore' },
    { command: 'node serve.mjs processes 8692', url: 'http://127.0.0.1:8692/api/query/status', timeout: 180_000, reuseExistingServer: false, stdout: 'ignore' },
    { command: 'node serve.mjs deployment 8691', url: 'http://127.0.0.1:8691/api/query/status', timeout: 300_000, reuseExistingServer: false, stdout: 'ignore' },
    { command: 'node serve.mjs deployment-missing 8690', url: 'http://127.0.0.1:8690/api/query/status', timeout: 300_000, reuseExistingServer: false, stdout: 'ignore' },
    { command: 'node serve.mjs deployment-many 8700', url: 'http://127.0.0.1:8700/api/query/status', timeout: 300_000, reuseExistingServer: false, stdout: 'ignore' },
    { command: 'node serve.mjs system 8689', url: 'http://127.0.0.1:8689/api/query/status', timeout: 240_000, reuseExistingServer: false, stdout: 'ignore' },
    { command: 'node serve.mjs empty 8699', url: 'http://127.0.0.1:8699/api/query/status', timeout: 60_000, reuseExistingServer: false, stdout: 'ignore' },
  ],
});
