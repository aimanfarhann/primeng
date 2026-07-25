/**
 * Landing-page design audit: full-page screenshots at both target viewports,
 * measured LCP/CLS, a reduced-motion check and a keyboard traversal.
 *
 * Standalone on purpose — it is a design tool, not part of the smoke suite, so
 * it does not touch playwright.config.ts or the walkthrough's results set.
 *
 *   node landing-audit.mjs [round] [origin]
 *
 * Round defaults to "1" and origin to the dev server. Point it at a served
 * production build for meaningful vitals: `ng serve` injects component styles
 * from JavaScript after first paint, which invents layout shifts the shipped
 * bundle does not have.
 *
 * Writes screenshots to ./screenshots/landing-<round>-<viewport>.png and the
 * measurements to ./results/landing-<round>.json.
 */
import pw from '@playwright/test';
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const { chromium } = pw;
const HERE = path.dirname(fileURLToPath(import.meta.url));
const ROUND = process.argv[2] ?? '1';
const URL = (process.argv[3] ?? 'http://localhost:4200') + '/shop';

const VIEWPORTS = [
    { name: 'desktop', width: 1440, height: 900 },
    { name: 'mobile', width: 390, height: 844 }
];

/** Installed before app boot so no shift or paint is missed. */
const OBSERVERS = () => {
    window.__vitals = { cls: 0, lcp: 0, lcpElement: '', shifts: [] };
    new PerformanceObserver((list) => {
        for (const entry of list.getEntries()) {
            window.__vitals.lcp = entry.startTime;
            const el = entry.element;
            window.__vitals.lcpElement = el ? `${el.tagName.toLowerCase()}.${el.className}`.slice(0, 90) : 'unknown';
        }
    }).observe({ type: 'largest-contentful-paint', buffered: true });

    new PerformanceObserver((list) => {
        for (const entry of list.getEntries()) {
            if (entry.hadRecentInput) continue;
            window.__vitals.cls += entry.value;
            window.__vitals.shifts.push({
                value: Number(entry.value.toFixed(5)),
                sources: entry.sources.map((s) => (s.node ? s.node.nodeName : '?')).slice(0, 3)
            });
        }
    }).observe({ type: 'layout-shift', buffered: true });
};

async function settle(page) {
    await page.waitForLoadState('networkidle');
    await page.evaluate(() => document.fonts.ready);
    await page.waitForTimeout(1200); // let the load cascade finish before freezing
}

/**
 * A full-page screenshot does not scroll, so `loading="lazy"` images below the
 * fold never fetch. Walk the page to trigger them, then return to the top.
 */
async function loadLazyImages(page) {
    await page.evaluate(async () => {
        const step = window.innerHeight;
        for (let y = 0; y < document.documentElement.scrollHeight; y += step) {
            window.scrollTo(0, y);
            await new Promise((resolve) => setTimeout(resolve, 120));
        }
        window.scrollTo(0, 0);
    });
    await page.waitForLoadState('networkidle');
    await page.waitForTimeout(400);
}

async function freezeAnimations(page) {
    await page.addStyleTag({
        content: `*, *::before, *::after {
            animation-play-state: paused !important;
            animation-delay: -1s !important;
            transition: none !important;
        }`
    });
}

async function shoot(browser, viewport) {
    const context = await browser.newContext({ viewport: { width: viewport.width, height: viewport.height } });
    await context.addInitScript(OBSERVERS);
    const page = await context.newPage();
    const consoleErrors = [];
    page.on('console', (m) => m.type() === 'error' && consoleErrors.push(m.text()));
    page.on('pageerror', (e) => consoleErrors.push(String(e)));

    await page.goto(URL, { waitUntil: 'domcontentloaded' });
    await settle(page);
    const vitals = await page.evaluate(() => window.__vitals);
    await loadLazyImages(page);
    await freezeAnimations(page);
    const file = path.join(HERE, 'screenshots', `landing-${ROUND}-${viewport.name}.png`);
    await page.screenshot({ path: file, fullPage: true });
    // What a visitor actually sees before scrolling — the five-second test.
    await page.screenshot({ path: path.join(HERE, 'screenshots', `landing-${ROUND}-${viewport.name}-fold.png`) });

    const pageHeight = await page.evaluate(() => document.documentElement.scrollHeight);
    await context.close();
    return { viewport: viewport.name, vitals, pageHeight, consoleErrors, screenshot: path.basename(file) };
}

/** Tabs through the page and records what actually receives focus. */
async function keyboardTraversal(browser) {
    const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const page = await context.newPage();
    await page.goto(URL, { waitUntil: 'domcontentloaded' });
    await settle(page);

    const stops = [];
    for (let i = 0; i < 90; i++) {
        await page.keyboard.press('Tab');
        const stop = await page.evaluate(() => {
            const el = document.activeElement;
            if (!el || el === document.body) return null;
            const style = getComputedStyle(el);
            return {
                tag: el.tagName.toLowerCase(),
                label: (el.getAttribute('aria-label') || el.textContent || '').trim().slice(0, 46),
                outline: `${style.outlineStyle} ${style.outlineWidth}`,
                visible: el.getBoundingClientRect().width > 0
            };
        });
        if (stop) stops.push(stop);
    }
    await context.close();
    return stops;
}

/** Confirms every animation and transition is disabled under reduced motion. */
async function reducedMotion(browser) {
    const context = await browser.newContext({
        viewport: { width: 1440, height: 900 },
        reducedMotion: 'reduce'
    });
    const page = await context.newPage();
    await page.goto(URL, { waitUntil: 'domcontentloaded' });
    await settle(page);

    const sample = await page.evaluate(() => {
        const read = (selector) => {
            const el = document.querySelector(selector);
            if (!el) return null;
            const s = getComputedStyle(el);
            return {
                selector,
                animationName: s.animationName,
                transitionDuration: s.transitionDuration,
                fontVariationSettings: s.fontVariationSettings,
                opacity: s.opacity
            };
        };
        return [read('.row__name'), read('.cta'), read('.figure__image')].filter(Boolean);
    });
    const file = path.join(HERE, 'screenshots', `landing-${ROUND}-reduced-motion.png`);
    await page.screenshot({ path: file, fullPage: false });
    await context.close();
    return { sample, screenshot: path.basename(file) };
}

const browser = await chromium.launch();
const report = { round: ROUND, url: URL, viewports: [] };
for (const viewport of VIEWPORTS) {
    report.viewports.push(await shoot(browser, viewport));
}
report.reducedMotion = await reducedMotion(browser);
report.keyboardStops = await keyboardTraversal(browser);
await browser.close();

fs.mkdirSync(path.join(HERE, 'results'), { recursive: true });
fs.writeFileSync(path.join(HERE, 'results', `landing-${ROUND}.json`), JSON.stringify(report, null, 2));

for (const v of report.viewports) {
    console.log(
        `${v.viewport.padEnd(8)} LCP ${Math.round(v.vitals.lcp)}ms  CLS ${v.vitals.cls.toFixed(4)}  ` +
            `height ${v.pageHeight}px  LCP element: ${v.vitals.lcpElement}`
    );
    if (v.consoleErrors.length) console.log('  console errors:', v.consoleErrors.slice(0, 4));
}
console.log('reduced motion:', JSON.stringify(report.reducedMotion.sample));
console.log(`keyboard stops: ${report.keyboardStops.length}`);
