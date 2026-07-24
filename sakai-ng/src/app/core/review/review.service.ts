import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';
import { Page } from '@/app/core/catalog/catalog.models';

export interface ReviewResponse {
    id: string;
    rating: number;
    title: string | null;
    body: string | null;
    status: string;
    authorName: string;
    verifiedPurchase: boolean;
    createdAt: string;
}

export interface RatingSummary {
    average: number;
    count: number;
    breakdown: Record<number, number>;
}

export interface AdminReviewResponse {
    id: string;
    productId: string;
    productName: string;
    authorEmail: string;
    rating: number;
    title: string | null;
    body: string | null;
    status: string;
    createdAt: string;
}

export interface ReviewRequest {
    rating: number;
    title: string;
    body: string;
}

@Injectable({ providedIn: 'root' })
export class ReviewService {
    private readonly http = inject(HttpClient);
    private readonly api = environment.apiUrl;

    listForProduct(productId: string, page = 0, size = 10): Observable<Page<ReviewResponse>> {
        const params = new HttpParams().set('page', page).set('size', size);
        return this.http.get<Page<ReviewResponse>>(`${this.api}/products/${productId}/reviews`, { params });
    }

    summary(productId: string): Observable<RatingSummary> {
        return this.http.get<RatingSummary>(`${this.api}/products/${productId}/reviews/summary`);
    }

    create(productId: string, request: ReviewRequest): Observable<ReviewResponse> {
        return this.http.post<ReviewResponse>(`${this.api}/products/${productId}/reviews`, request);
    }

    update(id: string, request: ReviewRequest): Observable<ReviewResponse> {
        return this.http.patch<ReviewResponse>(`${this.api}/reviews/${id}`, request);
    }

    remove(id: string): Observable<void> {
        return this.http.delete<void>(`${this.api}/reviews/${id}`);
    }

    myReviews(): Observable<ReviewResponse[]> {
        return this.http.get<ReviewResponse[]>(`${this.api}/me/reviews`);
    }

    // ---- Admin moderation ----

    adminList(status: string, page = 0, size = 20): Observable<Page<AdminReviewResponse>> {
        const params = new HttpParams().set('status', status).set('page', page).set('size', size);
        return this.http.get<Page<AdminReviewResponse>>(`${this.api}/admin/reviews`, { params });
    }

    approve(id: string): Observable<void> {
        return this.http.post<void>(`${this.api}/admin/reviews/${id}/approve`, {});
    }

    reject(id: string): Observable<void> {
        return this.http.post<void>(`${this.api}/admin/reviews/${id}/reject`, {});
    }
}
