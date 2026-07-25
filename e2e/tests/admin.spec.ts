import { test, expect, type Page } from '@playwright/test';
import { smokeScreen, recordBlocked } from './smoke';

const TIER = 'admin';

/** Admin list screen: heading present + the data table rendered (rows or its empty state). */
function tableScreen(screen: string, path: string, heading: string) {
    test(screen, async ({ page }, testInfo) => {
        await smokeScreen(page, testInfo, {
            screen,
            tier: TIER,
            path,
            ready: async (p: Page) => {
                await expect(p.getByRole('heading', { name: heading })).toBeVisible();
                await expect(p.locator('p-table, .p-datatable').first()).toBeVisible();
            }
        });
    });
}

test('dashboard', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'dashboard',
        tier: TIER,
        path: '/',
        ready: async (p) => {
            await expect(p.locator('app-dashboard .card').first()).toBeVisible();
            await expect(p.getByText('Revenue', { exact: true })).toBeVisible(); // an admin stat card
            await expect(p.getByText('Low Stock', { exact: true })).toBeVisible(); // Phase 15 card
        }
    });
});

tableScreen('products', '/admin/products', 'Products');
tableScreen('inventory', '/admin/inventory', 'Inventory');
tableScreen('orders', '/admin/orders', 'Orders');
tableScreen('coupons', '/admin/coupons', 'Coupons');
tableScreen('reviews', '/admin/reviews', 'Review moderation');
tableScreen('collections', '/admin/collections', 'Collections');
tableScreen('returns', '/admin/returns', 'Returns');
tableScreen('audit-log', '/admin/audit-log', 'Audit log');

test('reports', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'reports',
        tier: TIER,
        path: '/admin/reports',
        ready: async (p) => {
            await expect(p.getByRole('heading', { name: 'Sales report' })).toBeVisible();
            await expect(p.getByRole('heading', { name: 'By day' })).toBeVisible(); // report section
            await expect(p.getByRole('heading', { name: 'Low stock' })).toBeVisible();
        }
    });
});

// Checklist admin screens with no UI route — recorded as blocked (screen does not exist).
test('admin-screens-absent', async () => {
    recordBlocked('categories', TIER, 'No UI route/nav. Backend AdminCategoryController exists but there is no /admin/categories screen.');
    recordBlocked('customers', TIER, 'No UI route/nav. Backend AdminCustomerController exists but there is no /admin/customers screen.');
});
