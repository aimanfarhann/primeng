import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';

const SESSION_KEY = 'sakai_cart_session';

export interface ShippingOption {
    id: string;
    name: string;
    price: number;
    estimatedDays: number;
}

export interface CheckoutSummary {
    subtotal: number;
    discountTotal: number;
    shippingTotal: number;
    taxTotal: number;
    grandTotal: number;
    appliedCoupon: string | null;
    totalWeightGrams: number;
    shippingOptions: ShippingOption[];
}

export interface AddressInput {
    recipientName: string;
    phone: string;
    line1: string;
    line2?: string;
    city: string;
    state: string;
    postcode: string;
    country: string;
}

export interface PlaceOrderRequest {
    shippingAddress: AddressInput;
    region: string;
    shippingRateId?: string;
    couponCode?: string;
    customerEmail?: string;
    notes?: string;
}

export interface OrderResponse {
    orderNumber: string;
    status: string;
    customerEmail: string;
    subtotal: number;
    discountTotal: number;
    shippingTotal: number;
    taxTotal: number;
    grandTotal: number;
    currency: string;
    couponCode: string | null;
    placedAt: string | null;
    carrier: string | null;
    trackingNumber: string | null;
    items: {
        id: string;
        variantId: string;
        sku: string;
        productName: string;
        attributes: Record<string, string>;
        unitPrice: number;
        quantity: number;
        lineTotal: number;
    }[];
    paymentRedirectUrl: string | null;
}

export interface OrderStatus {
    orderNumber: string;
    orderStatus: string;
    paymentStatus: string;
}

@Injectable({ providedIn: 'root' })
export class CheckoutService {
    private readonly http = inject(HttpClient);
    private readonly api = environment.apiUrl;

    shippingOptions(region: string): Observable<ShippingOption[]> {
        const params = new HttpParams().set('region', region);
        return this.http.get<ShippingOption[]>(`${this.api}/checkout/shipping-options`, { params, headers: this.headers() });
    }

    preview(region: string, couponCode?: string, shippingRateId?: string): Observable<CheckoutSummary> {
        return this.http.post<CheckoutSummary>(`${this.api}/checkout/session`,
            { region, couponCode: couponCode || null, shippingRateId: shippingRateId || null }, { headers: this.headers() });
    }

    placeOrder(request: PlaceOrderRequest): Observable<OrderResponse> {
        const headers = { ...this.headers(), 'Idempotency-Key': crypto.randomUUID() };
        return this.http.post<OrderResponse>(`${this.api}/orders`, request, { headers });
    }

    status(orderNumber: string): Observable<OrderStatus> {
        return this.http.get<OrderStatus>(`${this.api}/payments/${orderNumber}/status`);
    }

    /** Guest order lookup: returns the order only when order number and email both match (else 404). */
    lookupOrder(orderNumber: string, email: string): Observable<OrderResponse> {
        return this.http.post<OrderResponse>(`${this.api}/orders/lookup`, { orderNumber, email });
    }

    myOrders(page = 0, size = 20): Observable<{ content: OrderResponse[]; totalElements: number }> {
        const params = new HttpParams().set('page', page).set('size', size);
        return this.http.get<{ content: OrderResponse[]; totalElements: number }>(`${this.api}/me/orders`, { params });
    }

    myOrder(orderNumber: string): Observable<OrderResponse> {
        return this.http.get<OrderResponse>(`${this.api}/me/orders/${orderNumber}`);
    }

    myOrderInvoice(orderNumber: string): Observable<Blob> {
        return this.http.get(`${this.api}/me/orders/${orderNumber}/invoice.pdf`, { responseType: 'blob' });
    }

    private headers(): Record<string, string> {
        const token = localStorage.getItem(SESSION_KEY);
        return token ? { 'X-Cart-Session': token } : {};
    }
}
