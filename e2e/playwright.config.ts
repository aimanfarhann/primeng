import { defineConfig, devices } from '@playwright/test';

/**
 * UI smoke walkthrough — standalone (not part of the SPEC line). One Chromium,
 * three tiers via saved storage state. Serial + single worker so stateful
 * journeys stay deterministic against the freshly-seeded database.
 */
export default defineConfig({
    testDir: './tests',
    globalSetup: './global-setup.ts',
    fullyParallel: false,
    workers: 1,
    retries: 1, // one retry so `trace: on-first-retry` captures a debuggable trace on red
    timeout: 45_000,
    expect: { timeout: 10_000 },
    reporter: [['html', { open: 'never' }], ['list']],
    use: {
        baseURL: 'http://localhost:4200',
        trace: 'on-first-retry',
        screenshot: 'off', // the smoke helper takes explicit full-page screenshots
        viewport: { width: 1440, height: 900 },
        actionTimeout: 10_000,
        navigationTimeout: 20_000
    },
    projects: [
        {
            name: 'public',
            testMatch: /public\.spec\.ts/,
            use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 900 } }
        },
        {
            name: 'customer',
            testMatch: /customer\.spec\.ts/,
            use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 900 }, storageState: './.auth/customer.json' }
        },
        {
            name: 'admin',
            testMatch: /admin\.spec\.ts/,
            use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 900 }, storageState: './.auth/admin.json' }
        },
        {
            name: 'journeys',
            testMatch: /journeys\.spec\.ts/,
            use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 900 }, storageState: './.auth/customer.json' }
        }
    ]
});
