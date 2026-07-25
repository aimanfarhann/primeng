import { test, expect } from '@playwright/test';
import { smokeScreen } from './smoke';

const TIER = 'public';
const PRODUCT_SLUG = 'aurora-wireless-headphones';
const PRODUCT_NAME = 'Aurora Wireless Headphones';

test('home', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'home',
        tier: TIER,
        path: '/shop',
        ready: async (p) => {
            await expect(p.getByRole('heading', { level: 1 })).toContainText('the shop sells');
            await expect(p.locator('.row__name').first()).toBeVisible(); // the product index rendered
        }
    });
});

test('product-listing', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'product-listing',
        tier: TIER,
        path: '/shop/products',
        ready: async (p) => {
            await expect(p.getByText('Filters')).toBeVisible();
            const card = p.locator('a[href*="/shop/"]').first();
            const empty = p.getByText('No products match your filters.');
            await expect(card.or(empty)).toBeVisible();
        }
    });
});

test('search-results', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'search-results',
        tier: TIER,
        path: '/shop/products?q=aurora',
        ready: async (p) => {
            await expect(p.getByText('Filters')).toBeVisible();
            const card = p.locator('a[href*="/shop/"]').first();
            const empty = p.getByText(/no products|did you mean/i);
            await expect(card.or(empty)).toBeVisible();
        }
    });
});

test('product-detail', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'product-detail',
        tier: TIER,
        path: `/shop/${PRODUCT_SLUG}`,
        ready: async (p) => {
            await expect(p.getByRole('heading', { name: PRODUCT_NAME })).toBeVisible();
            await expect(p.getByRole('button', { name: /add to cart|select options/i }).first()).toBeVisible();
            await expect(p.getByText('Ratings & reviews')).toBeVisible();
        }
    });
});

test('cart', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'cart',
        tier: TIER,
        path: '/shop/cart',
        ready: async (p) => {
            await expect(p.getByRole('heading', { name: 'Your cart' })).toBeVisible();
        }
    });
});

// NOTE: /shop/checkout requires a populated cart — direct-nav with an empty cart
// legitimately 400s on POST /api/checkout/session. Checkout is smoke-tested with a
// real cart in the checkout journey (journeys.spec.ts).

test('track-order', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'track-order',
        tier: TIER,
        path: '/shop/track',
        ready: async (p) => {
            await expect(p.getByText('Track my order')).toBeVisible();
        }
    });
});

test('login', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'login',
        tier: TIER,
        path: '/auth/login',
        ready: async (p) => {
            await expect(p.getByText('Sign in to continue')).toBeVisible();
            await expect(p.getByRole('button', { name: /sign in/i })).toBeVisible();
        }
    });
});

test('register', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'register',
        tier: TIER,
        path: '/auth/register',
        ready: async (p) => {
            await expect(p.getByText('Create your account')).toBeVisible();
        }
    });
});

test('forgot-password', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'forgot-password',
        tier: TIER,
        path: '/auth/forgot-password',
        ready: async (p) => {
            await expect(p.getByText('Forgot password?')).toBeVisible();
        }
    });
});

test('notfound', async ({ page }, testInfo) => {
    await smokeScreen(page, testInfo, {
        screen: 'notfound',
        tier: TIER,
        path: '/this-route-does-not-exist',
        allowNotfound: true,
        ready: async (p) => {
            // The wildcard redirects here; a 404 screen is the *expected* content.
            await expect(p.getByText(/not found|404|doesn.t exist/i).first()).toBeVisible();
        }
    });
});
