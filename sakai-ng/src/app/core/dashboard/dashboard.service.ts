import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';

export interface DashboardStats {
    orders: number;
    newOrders: number;
    revenue: number;
    revenueGrowthPercent: number;
    customers: number;
    newCustomers: number;
    comments: number;
    respondedComments: number;
}

/**
 * Fetches protected dashboard figures from the backend.
 */
@Injectable({ providedIn: 'root' })
export class DashboardService {
    private readonly http = inject(HttpClient);

    getStats(): Observable<DashboardStats> {
        return this.http.get<DashboardStats>(`${environment.apiUrl}/dashboard/stats`);
    }
}
