import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';

/**
 * Store-wide operational figures for the admin dashboard. Every value is
 * derived from real data on the backend (orders, users, catalog).
 */
export interface DashboardMetrics {
    totalOrders: number;
    paidOrders: number;
    pendingOrders: number;
    revenue: number;
    customers: number;
    activeProducts: number;
    lowStockVariants: number;
}

@Injectable({ providedIn: 'root' })
export class DashboardService {
    private readonly http = inject(HttpClient);

    getMetrics(): Observable<DashboardMetrics> {
        return this.http.get<DashboardMetrics>(`${environment.apiUrl}/admin/dashboard/metrics`);
    }
}
