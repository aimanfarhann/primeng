import { test, expect } from '@playwright/test';
import { smokeScreen, recordBlocked } from './smoke';

const TIER = 'customer';

test('dashboard', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'dashboard',
        tier: TIER,
        path: '/',
        ready: async (p) => {
            // Customer dashboard: admin StatsWidget is hidden; demo widgets still render cards.
            await expect(p.locator('app-dashboard .card').first()).toBeVisible();
        }
    });
});

test('order-history', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'order-history',
        tier: TIER,
        path: '/shop/orders',
        ready: async (p) => {
            await expect(p.getByRole('heading', { name: 'My orders' })).toBeVisible();
            // rows (order numbers render as span.font-mono) OR the empty state
            const hasRows = (await p.locator('span.font-mono').count()) > 0;
            if (!hasRows) {
                await expect(p.getByText('No orders yet.')).toBeVisible();
            }
        }
    });
});

test('wishlist', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'wishlist',
        tier: TIER,
        path: '/shop/wishlist',
        ready: async (p) => {
            await expect(p.getByRole('heading', { name: 'My wishlist' })).toBeVisible();
        }
    });
});

// Checklist items with no UI route — recorded as blocked (screen does not exist).
test('account-screens-absent', async () => {
    recordBlocked('profile-account', TIER, 'No UI route exists. Backend /api/me only; account page deferred (Phase 2).');
    recordBlocked('address-book', TIER, 'No UI route exists. Backend /api/me/addresses only; addresses entered inline at checkout.');
});
