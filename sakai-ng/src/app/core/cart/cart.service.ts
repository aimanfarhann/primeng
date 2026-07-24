import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { environment } from '@/environments/environment';
import { CartResponse } from './cart.models';

const SESSION_KEY = 'sakai_cart_session';

/**
 * Owns cart state. Sends the guest session token as `X-Cart-Session`; when the
 * user is logged in the auth interceptor's bearer token takes precedence and
 * the backend uses the user's cart instead.
 */
@Injectable({ providedIn: 'root' })
export class CartService {
    private readonly http = inject(HttpClient);
    private readonly api = environment.apiUrl;

    private readonly cartSignal = signal<CartResponse | null>(null);
    readonly cart = this.cartSignal.asReadonly();
    readonly itemCount = computed(() => this.cartSignal()?.itemCount ?? 0);
    readonly subtotal = computed(() => this.cartSignal()?.subtotal ?? 0);

    load(): void {
        this.http.get<CartResponse>(`${this.api}/cart`, { headers: this.headers() })
            .subscribe({ next: (cart) => this.cartSignal.set(cart), error: () => undefined });
    }

    addItem(variantId: string, quantity: number): Observable<CartResponse> {
        return this.http
            .post<CartResponse>(`${this.api}/cart/items`, { variantId, quantity }, { headers: this.headers() })
            .pipe(tap((cart) => this.cartSignal.set(cart)));
    }

    updateItem(itemId: string, quantity: number): Observable<CartResponse> {
        return this.http
            .patch<CartResponse>(`${this.api}/cart/items/${itemId}`, { quantity }, { headers: this.headers() })
            .pipe(tap((cart) => this.cartSignal.set(cart)));
    }

    removeItem(itemId: string): Observable<CartResponse> {
        return this.http
            .delete<CartResponse>(`${this.api}/cart/items/${itemId}`, { headers: this.headers() })
            .pipe(tap((cart) => this.cartSignal.set(cart)));
    }

    /** Merge the guest cart into the user's cart after login, then drop the guest token. */
    mergeAfterLogin(): void {
        this.http.post<CartResponse>(`${this.api}/cart/merge`, {}, { headers: this.headers() }).subscribe({
            next: (cart) => {
                this.cartSignal.set(cart);
                localStorage.removeItem(SESSION_KEY);
            },
            error: () => undefined
        });
    }

    getCartId(): string | null {
        return this.cartSignal()?.id ?? null;
    }

    private headers(): Record<string, string> {
        return { 'X-Cart-Session': this.sessionToken() };
    }

    private sessionToken(): string {
        let token = localStorage.getItem(SESSION_KEY);
        if (!token) {
            token = crypto.randomUUID();
            localStorage.setItem(SESSION_KEY, token);
        }
        return token;
    }
}
