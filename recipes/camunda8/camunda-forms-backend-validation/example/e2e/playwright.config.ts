import { defineConfig, devices } from '@playwright/test';

// One running stack (../../e2e.sh starts it); the tests start their own applications, one after another.
export default defineConfig({
  testDir: './test',
  timeout: 120_000,
  expect: { timeout: 30_000 },
  workers: 1,
  forbidOnly: true,
  reporter: [['list']],
  use: {
    ...devices['Desktop Chrome'],
    baseURL: process.env['BASE_URL'] ?? 'http://localhost:3000',
    viewport: { width: 1280, height: 900 },
    locale: 'en-US',
    timezoneId: 'Europe/Berlin',
    trace: 'retain-on-failure'
  }
});
