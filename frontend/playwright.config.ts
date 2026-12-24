import { defineConfig } from '@playwright/test'

// Browser tests of the whole app (the jar or Docker image, with MySQL and the sample data): see e2e/ and the README.
// They change data, so point them only at an app whose database can be thrown away: scripts/browser-tests.ps1 makes one.
export default defineConfig({
  testDir: './e2e',
  // One at a time and no retries: the tests share one database, and a second try would find the first one's data.
  workers: 1,
  retries: 0,
  forbidOnly: !!process.env.CI,
  timeout: 60_000,
  expect: { timeout: 10_000 },
  reporter: [['list'], ['html', { open: 'never' }], ...(process.env.CI ? [['github'] as const] : [])],
  use: {
    actionTimeout: 10_000,
    baseURL: process.env.E2E_URL ?? 'http://localhost:8082',
    channel: 'chrome', // the installed Chrome, so nothing is downloaded; GitHub's machines have it too
    locale: 'en-US',
  },
})
