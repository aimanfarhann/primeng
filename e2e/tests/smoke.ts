import { expect, type Page, type TestInfo } from '@playwright/test';
import * as fs from 'fs';
import * as path from 'path';

const RESULTS_DIR = path.join(__dirname, '..', 'results');
const SHOTS_DIR = path.join(__dirname, '..', 'screenshots');

export interface ScreenResult {
    screen: string;
    tier: string;
    path: string;
    status: 'pass' | 'fail' | 'blocked';
    consoleErrors: string[];
    pageErrors: string[];
    failedRequests: string[];
    noise: string[];
    notes: string[];
}

export interface SmokeOptions {
    screen: string;
    tier: string;
    /** URL to navigate to; omit when the caller has already navigated (journeys). */
    path?: string;
    /** Assert the screen's defining content (throws if the screen didn't really render). */
    ready: (page: Page) => Promise<void>;
    /** Set for the 404 screen itself, where landing on /notfound is the expected content. */
    allowNotfound?: boolean;
}

// Console output that is not an app defect: pre-refresh 401s, and demo/CDN asset
// failures (Sakai template images/fonts, favicon) that need the public internet.
const BENIGN_CONSOLE = [
    /status of 401/i,
    /favicon/i,
    /primefaces\.org/i,
    /cdnfonts|fonts\.(googleapis|gstatic)/i,
    /ResizeObserver loop/i,
    /Failed to load resource.*\.(png|jpe?g|svg|gif|webp|woff2?|ico)(\?|$)/i
];

function isRealFailedRequest(status: number, url: string): boolean {
    if (status >= 500) return true;
    if (status === 401) return false; // interceptor refreshes + retries
    if (status >= 400) return url.includes('/api/'); // API 4xx is real; asset 4xx is noise
    return false;
}

function classifyConsole(text: string): 'noise' | 'error' {
    return BENIGN_CONSOLE.some((re) => re.test(text)) ? 'noise' : 'error';
}

function write(result: ScreenResult): void {
    fs.mkdirSync(RESULTS_DIR, { recursive: true });
    const file = path.join(RESULTS_DIR, `${result.tier}-${result.screen}.json`.replace(/[^a-z0-9.\-]/gi, '_'));
    fs.writeFileSync(file, JSON.stringify(result, null, 2));
}

/** Records a screen that cannot be reached/tested, with a reason. Never fails the run. */
export function recordBlocked(screen: string, tier: string, reason: string, pathHint = '—'): void {
    write({
        screen,
        tier,
        path: pathHint,
        status: 'blocked',
        consoleErrors: [],
        pageErrors: [],
        failedRequests: [],
        noise: [],
        notes: [reason]
    });
}

/**
 * Drives one screen and asserts the eight "not broken" checks. Always writes a
 * result JSON; throws at the end when the screen is broken so the HTML report
 * goes red and a trace is captured on retry.
 */
export async function smokeScreen(page: Page, testInfo: TestInfo, opts: SmokeOptions): Promise<void> {
    const result: ScreenResult = {
        screen: opts.screen,
        tier: opts.tier,
        path: opts.path ?? page.url(),
        status: 'pass',
        consoleErrors: [],
        pageErrors: [],
        failedRequests: [],
        noise: [],
        notes: []
    };

    page.on('pageerror', (err) => result.pageErrors.push(err.message.split('\n')[0]));
    page.on('console', (msg) => {
        if (msg.type() !== 'error') return;
        const text = msg.text();
        (classifyConsole(text) === 'noise' ? result.noise : result.consoleErrors).push(text);
    });
    page.on('response', (res) => {
        const status = res.status();
        if (status < 400) return;
        const line = `${status} ${res.request().method()} ${res.url()}`;
        if (isRealFailedRequest(status, res.url())) result.failedRequests.push(line);
        else result.noise.push(line);
    });

    try {
        if (opts.path) {
            await page.goto(opts.path, { waitUntil: 'domcontentloaded' });
        }
        // (5) key content actually rendered — the caller's defining assertion
        await opts.ready(page);

        // (7) loading states resolve — no spinner left hanging
        await expect(page.locator('.p-progressspinner, .p-progress-spinner')).toHaveCount(0, { timeout: 12_000 });

        // (6) no RFC-7807 error toast once the screen settles
        await expect(page.locator('.p-toast-message-error')).toHaveCount(0);
    } catch (err) {
        result.status = 'fail';
        result.notes.push(`assertion: ${(err as Error).message.split('\n')[0]}`);
    }

    // (1) navigation succeeded — not sitting on the wildcard 404 route
    if (!opts.allowNotfound && page.url().includes('/notfound')) {
        result.status = 'fail';
        result.notes.push(`redirected to /notfound (url=${page.url()})`);
    }
    // (2)(3)(4) exceptions / console errors / failed API calls
    if (result.pageErrors.length) result.status = 'fail';
    if (result.consoleErrors.length) result.status = 'fail';
    if (result.failedRequests.length) result.status = 'fail';

    // (8) full-page screenshot (first-class deliverable)
    fs.mkdirSync(SHOTS_DIR, { recursive: true });
    const shot = path.join(SHOTS_DIR, `${opts.tier}-${opts.screen}.png`.replace(/[^a-z0-9.\-]/gi, '_'));
    await page.screenshot({ path: shot, fullPage: true }).catch(() => undefined);

    write(result);

    if (result.status !== 'pass') {
        const detail = [
            ...result.notes,
            ...result.pageErrors.map((e) => `pageerror: ${e}`),
            ...result.consoleErrors.map((e) => `console: ${e}`),
            ...result.failedRequests.map((e) => `request: ${e}`)
        ].join(' | ');
        throw new Error(`[${opts.tier}] ${opts.screen} — ${detail}`);
    }
}
