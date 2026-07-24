import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, tap } from 'rxjs';
import { environment } from '@/environments/environment';
import { AuthResponse, AuthUser, LoginRequest, RegisterRequest } from './auth.models';

const TOKEN_KEY = 'sakai_auth_token';
const USER_KEY = 'sakai_auth_user';

/**
 * Owns the authenticated session: talks to the backend, persists the JWT and
 * user in localStorage, and exposes reactive auth state via signals.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
    private readonly http = inject(HttpClient);
    private readonly router = inject(Router);
    private readonly authUrl = `${environment.apiUrl}/auth`;

    private readonly currentUserSignal = signal<AuthUser | null>(this.readStoredUser());

    /** The signed-in user, or null when logged out. */
    readonly currentUser = this.currentUserSignal.asReadonly();

    /** True while a valid session is present. */
    readonly isAuthenticated = computed(() => this.currentUserSignal() !== null);

    login(credentials: LoginRequest): Observable<AuthResponse> {
        // withCredentials so the browser stores the httpOnly refresh cookie.
        return this.http
            .post<AuthResponse>(`${this.authUrl}/login`, credentials, { withCredentials: true })
            .pipe(tap((response) => this.storeSession(response)));
    }

    register(payload: RegisterRequest): Observable<AuthResponse> {
        return this.http
            .post<AuthResponse>(`${this.authUrl}/register`, payload, { withCredentials: true })
            .pipe(tap((response) => this.storeSession(response)));
    }

    /** Exchanges the httpOnly refresh cookie for a new access token. */
    refresh(): Observable<AuthResponse> {
        return this.http
            .post<AuthResponse>(`${this.authUrl}/refresh`, {}, { withCredentials: true })
            .pipe(tap((response) => this.storeSession(response)));
    }

    forgotPassword(email: string): Observable<unknown> {
        return this.http.post(`${this.authUrl}/forgot-password`, { email });
    }

    resetPassword(token: string, newPassword: string): Observable<unknown> {
        return this.http.post(`${this.authUrl}/reset-password`, { token, newPassword });
    }

    logout(): void {
        // Best-effort server call clears the refresh cookie; the client clears the access token.
        this.http.post(`${this.authUrl}/logout`, {}, { withCredentials: true }).subscribe({ error: () => undefined });
        this.clearSession();
        this.router.navigate(['/auth/login']);
    }

    getToken(): string | null {
        return localStorage.getItem(TOKEN_KEY);
    }

    clearSession(): void {
        localStorage.removeItem(TOKEN_KEY);
        localStorage.removeItem(USER_KEY);
        this.currentUserSignal.set(null);
    }

    private storeSession(response: AuthResponse): void {
        localStorage.setItem(TOKEN_KEY, response.token);
        localStorage.setItem(USER_KEY, JSON.stringify(response.user));
        this.currentUserSignal.set(response.user);
    }

    private readStoredUser(): AuthUser | null {
        const raw = localStorage.getItem(USER_KEY);
        if (!raw) {
            return null;
        }
        try {
            return JSON.parse(raw) as AuthUser;
        } catch {
            return null;
        }
    }
}
