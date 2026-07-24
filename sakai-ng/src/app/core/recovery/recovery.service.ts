import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';

export interface WishlistItem {
    variantId: string;
    productSlug: string | null;
    productName: string;
    sku: string;
    attributes: Record<string, string>;
    price: number;
    available: number;
    primaryImageUrl: string | null;
}

@Injectable({ providedIn: 'root' })
export class RecoveryService {
    private readonly http = inject(HttpClient);
    private readonly api = environment.apiUrl;

    // ---- Wishlist (per-user) ----

    wishlist(): Observable<WishlistItem[]> {
        return this.http.get<WishlistItem[]>(`${this.api}/me/wishlist`);
    }

    addToWishlist(variantId: string): Observable<void> {
        return this.http.post<void>(`${this.api}/me/wishlist`, { variantId });
    }

    removeFromWishlist(variantId: string): Observable<void> {
        return this.http.delete<void>(`${this.api}/me/wishlist/${variantId}`);
    }

    // ---- Back-in-stock ----

    subscribeStockAlert(variantId: string, email?: string): Observable<void> {
        return this.http.post<void>(`${this.api}/variants/${variantId}/stock-alerts`, email ? { email } : {});
    }
}
