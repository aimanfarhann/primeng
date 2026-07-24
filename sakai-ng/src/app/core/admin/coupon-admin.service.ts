import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';

export interface CouponResponse {
    id: string;
    code: string;
    type: string;
    value: number;
    minSubtotal: number;
    maxDiscount: number | null;
    usageLimit: number | null;
    usageCount: number;
    perUserLimit: number | null;
    active: boolean;
}

export interface CouponRequest {
    code: string;
    type: string;
    value: number;
    minSubtotal: number;
    maxDiscount?: number | null;
    usageLimit?: number | null;
    perUserLimit?: number | null;
    active?: boolean;
}

@Injectable({ providedIn: 'root' })
export class CouponAdminService {
    private readonly http = inject(HttpClient);
    private readonly api = `${environment.apiUrl}/admin/coupons`;

    list(): Observable<CouponResponse[]> {
        return this.http.get<CouponResponse[]>(this.api);
    }

    create(request: CouponRequest): Observable<CouponResponse> {
        return this.http.post<CouponResponse>(this.api, request);
    }

    update(id: string, request: CouponRequest): Observable<CouponResponse> {
        return this.http.patch<CouponResponse>(`${this.api}/${id}`, request);
    }

    delete(id: string): Observable<void> {
        return this.http.delete<void>(`${this.api}/${id}`);
    }
}
