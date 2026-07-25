import { chromium, request, type FullConfig } from '@playwright/test';
import * as fs from 'fs';
import * as path from 'path';

const APP = 'http://localhost:4200';
const API = 'http://localhost:8080/api';
const AUTH_DIR = path.join(__dirname, '.auth');
const RESULTS_DIR = path.join(__dirname, 'results');

const TOKEN_KEY = 'sakai_auth_token';
const USER_KEY = 'sakai_auth_user';

/**
 * Authenticates admin and customer through the real API, then persists each
 * context's storage state (access token in localStorage + the httpOnly refresh
 * cookie, which Playwright keeps even though page JS cannot read it).
 */
async function saveAuthState(email: string, password: string, file: string): Promise<void> {
    const api = await request.newContext();
    const response = await api.post(`${API}/auth/login`, { data: { email, password } });
    if (!response.ok()) {
        throw new Error(`Login failed for ${email}: ${response.status()} ${await response.text()}`);
    }
    const body = await response.json();
    const cookies = (await api.storageState()).cookies; // includes httpOnly refresh_token
    await api.dispose();

    const browser = await chromium.launch();
    const context = await browser.newContext();
    await context.addCookies(cookies);
    const page = await context.newPage();
    await page.goto(APP); // land on the app origin so localStorage can be seeded
    await page.evaluate(
        ([token, user, tokenKey, userKey]) => {
            localStorage.setItem(tokenKey, token);
            localStorage.setItem(userKey, user);
        },
        [body.token, JSON.stringify(body.user), TOKEN_KEY, USER_KEY] as const
    );
    await context.storageState({ path: file });
    await browser.close();
}

async function globalSetup(_config: FullConfig): Promise<void> {
    fs.mkdirSync(AUTH_DIR, { recursive: true });
    // Start each run from an empty results set so the aggregated table is current.
    fs.rmSync(RESULTS_DIR, { recursive: true, force: true });
    fs.mkdirSync(RESULTS_DIR, { recursive: true });

    await saveAuthState('admin@sakai.dev', 'admin123', path.join(AUTH_DIR, 'admin.json'));
    await saveAuthState('user@sakai.dev', 'user123', path.join(AUTH_DIR, 'customer.json'));
}

export default globalSetup;
