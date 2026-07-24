import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';
import { Page } from '@/app/core/catalog/catalog.models';

export interface OrderAdminSummary {
    orderNumber: string;
    customerEmail: string;
    status: string;
    grandTotal: number;
    currency: string;
    placedAt: string | null;
}

export interface StatusHistoryEntry {
    fromStatus: string | null;
    toStatus: string;
    changedBy: string;
    reason: string | null;
    at: string;
}

export interface OrderAdminDetail {
    id: string;
    orderNumber: string;
    customerEmail: string;
    status: string;
    paymentStatus: string;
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
    items: { sku: string; productName: string; attributes: Record<string, string>; unitPrice: number; quantity: number; lineTotal: number }[];
    history: StatusHistoryEntry[];
    allowedTransitions: string[];
}

@Injectable({ providedIn: 'root' })
export class OrderAdminService {
    private readonly http = inject(HttpClient);
    private readonly api = `${environment.apiUrl}/admin/orders`;

    list(page: number, size: number, status?: string): Observable<Page<OrderAdminSummary>> {
        let params = new HttpParams().set('page', page).set('size', size).set('sort', 'createdAt,desc');
        if (status) {
            params = params.set('status', status);
        }
        return this.http.get<Page<OrderAdminSummary>>(this.api, { params });
    }

    detail(orderNumber: string): Observable<OrderAdminDetail> {
        return this.http.get<OrderAdminDetail>(`${this.api}/${orderNumber}`);
    }

    transition(orderNumber: string, targetStatus: string, reason?: string, carrier?: string, trackingNumber?: string): Observable<OrderAdminDetail> {
        return this.http.post<OrderAdminDetail>(`${this.api}/${orderNumber}/transition`, { targetStatus, reason, carrier, trackingNumber });
    }

    refund(orderNumber: string, restock: boolean, reason: string): Observable<OrderAdminDetail> {
        return this.http.post<OrderAdminDetail>(`${this.api}/${orderNumber}/refund`, { restock, reason });
    }

    invoicePdf(orderNumber: string): Observable<Blob> {
        return this.http.get(`${this.api}/${orderNumber}/invoice.pdf`, { responseType: 'blob' });
    }
}
