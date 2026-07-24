import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AuthService } from '@/app/core/auth/auth.service';
import { DashboardMetrics, DashboardService } from '@/app/core/dashboard/dashboard.service';
import { PricePipe } from '@/app/shared/price.pipe';

/**
 * Top-of-dashboard KPI cards. Store-wide figures are an admin concern, so the
 * widget only renders (and only calls the admin metrics endpoint) for admins.
 */
@Component({
    standalone: true,
    selector: 'app-stats-widget',
    imports: [CommonModule, RouterModule, PricePipe],
    template: `
        @if (isAdmin()) {
            <div class="col-span-12 lg:col-span-6 xl:col-span-3">
                <div class="card mb-0">
                    <div class="flex justify-between mb-4">
                        <div>
                            <span class="block text-muted-color font-medium mb-4">Orders</span>
                            <div class="text-surface-900 dark:text-surface-0 font-medium text-xl">{{ metrics()?.totalOrders ?? '—' }}</div>
                        </div>
                        <div class="flex items-center justify-center bg-blue-100 dark:bg-blue-400/10 rounded-border" style="width: 2.5rem; height: 2.5rem">
                            <i class="pi pi-shopping-cart text-blue-500 text-xl!"></i>
                        </div>
                    </div>
                    <span class="text-primary font-medium">{{ metrics()?.paidOrders ?? 0 }} paid</span>
                    <span class="text-muted-color"> lifetime</span>
                </div>
            </div>
            <div class="col-span-12 lg:col-span-6 xl:col-span-3">
                <div class="card mb-0">
                    <div class="flex justify-between mb-4">
                        <div>
                            <span class="block text-muted-color font-medium mb-4">Revenue</span>
                            <div class="text-surface-900 dark:text-surface-0 font-medium text-xl">{{ (metrics()?.revenue | price) ?? '—' }}</div>
                        </div>
                        <div class="flex items-center justify-center bg-orange-100 dark:bg-orange-400/10 rounded-border" style="width: 2.5rem; height: 2.5rem">
                            <i class="pi pi-dollar text-orange-500 text-xl!"></i>
                        </div>
                    </div>
                    <span class="text-primary font-medium">{{ metrics()?.pendingOrders ?? 0 }} </span>
                    <span class="text-muted-color">awaiting payment</span>
                </div>
            </div>
            <div class="col-span-12 lg:col-span-6 xl:col-span-3">
                <div class="card mb-0">
                    <div class="flex justify-between mb-4">
                        <div>
                            <span class="block text-muted-color font-medium mb-4">Customers</span>
                            <div class="text-surface-900 dark:text-surface-0 font-medium text-xl">{{ (metrics()?.customers | number) ?? '—' }}</div>
                        </div>
                        <div class="flex items-center justify-center bg-cyan-100 dark:bg-cyan-400/10 rounded-border" style="width: 2.5rem; height: 2.5rem">
                            <i class="pi pi-users text-cyan-500 text-xl!"></i>
                        </div>
                    </div>
                    <span class="text-muted-color">registered accounts</span>
                </div>
            </div>
            <div class="col-span-12 lg:col-span-6 xl:col-span-3">
                <div class="card mb-0">
                    <div class="flex justify-between mb-4">
                        <div>
                            <span class="block text-muted-color font-medium mb-4">Active Products</span>
                            <div class="text-surface-900 dark:text-surface-0 font-medium text-xl">{{ metrics()?.activeProducts ?? '—' }}</div>
                        </div>
                        <div class="flex items-center justify-center bg-purple-100 dark:bg-purple-400/10 rounded-border" style="width: 2.5rem; height: 2.5rem">
                            <i class="pi pi-box text-purple-500 text-xl!"></i>
                        </div>
                    </div>
                    <span class="text-muted-color">published in catalog</span>
                </div>
            </div>
            <div class="col-span-12 lg:col-span-6 xl:col-span-3">
                <div class="card mb-0">
                    <div class="flex justify-between mb-4">
                        <div>
                            <span class="block text-muted-color font-medium mb-4">Low Stock</span>
                            <div class="text-surface-900 dark:text-surface-0 font-medium text-xl">{{ metrics()?.lowStockVariants ?? '—' }}</div>
                        </div>
                        <div class="flex items-center justify-center bg-red-100 dark:bg-red-400/10 rounded-border" style="width: 2.5rem; height: 2.5rem">
                            <i class="pi pi-exclamation-triangle text-red-500 text-xl!"></i>
                        </div>
                    </div>
                    <a routerLink="/admin/reports" class="text-primary font-medium cursor-pointer">variants need restocking</a>
                </div>
            </div>
        }
    `
})
export class StatsWidget implements OnInit {
    private readonly dashboardService = inject(DashboardService);
    private readonly authService = inject(AuthService);

    readonly metrics = signal<DashboardMetrics | null>(null);
    readonly isAdmin = computed(() => this.authService.currentUser()?.role === 'ADMIN');

    ngOnInit(): void {
        if (!this.isAdmin()) {
            return;
        }
        this.dashboardService.getMetrics().subscribe({
            next: (data) => this.metrics.set(data),
            error: () => this.metrics.set(null)
        });
    }
}
