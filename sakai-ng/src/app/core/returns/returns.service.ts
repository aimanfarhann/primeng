import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';
import { Page } from '@/app/core/catalog/catalog.models';

export interface ReturnItemLine {
    orderItemId: string;
    productName: string;
    sku: string;
    quantity: number;
    unitPrice: number;
}

export interface ReturnStatusEntry {
    fromStatus: string | null;
    toStatus: string;
    changedBy: string;
    note: string | null;
    at: string;
}

export interface ReturnResponse {
    id: string;
    orderNumber: string;
    status: string;
    reason: string;
    customerNote: string | null;
    adminNote: string | null;
    refundAmount: number | null;
    requestedAt: string;
    items: ReturnItemLine[];
    history: ReturnStatusEntry[];
    allowedTransitions: string[];
}

export interface AdminReturnSummary {
    id: string;
    orderNumber: string;
    customerEmail: string;
    status: string;
    reason: string;
    requestedAt: string;
}

export interface CreateReturnRequest {
    reason: string;
    customerNote: string;
    items: { orderItemId: string; quantity: number }[];
}

@Injectable({ providedIn: 'root' })
export class ReturnsService {
    private readonly http = inject(HttpClient);
    private readonly api = environment.apiUrl;

    // ---- Customer ----

    request(orderNumber: string, body: CreateReturnRequest): Observable<ReturnResponse> {
        return this.http.post<ReturnResponse>(`${this.api}/me/orders/${orderNumber}/returns`, body);
    }

    myReturns(): Observable<ReturnResponse[]> {
        return this.http.get<ReturnResponse[]>(`${this.api}/me/returns`);
    }

    cancel(id: string): Observable<ReturnResponse> {
        return this.http.post<ReturnResponse>(`${this.api}/me/returns/${id}/cancel`, {});
    }

    // ---- Admin ----

    adminList(status: string | undefined, page: number, size: number): Observable<Page<AdminReturnSummary>> {
        let params = new HttpParams().set('page', page).set('size', size);
        if (status) {
            params = params.set('status', status);
        }
        return this.http.get<Page<AdminReturnSummary>>(`${this.api}/admin/returns`, { params });
    }

    adminDetail(id: string): Observable<ReturnResponse> {
        return this.http.get<ReturnResponse>(`${this.api}/admin/returns/${id}`);
    }

    action(id: string, action: 'approve' | 'reject' | 'receive' | 'refund', note?: string): Observable<ReturnResponse> {
        return this.http.post<ReturnResponse>(`${this.api}/admin/returns/${id}/${action}`, note ? { note } : {});
    }
}
