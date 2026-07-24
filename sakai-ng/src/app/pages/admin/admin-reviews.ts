import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { SelectModule } from 'primeng/select';
import { TableLazyLoadEvent, TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { AdminReviewResponse, ReviewService } from '@/app/core/review/review.service';
import { StarRating } from '@/app/shared/star-rating';

@Component({
    selector: 'app-admin-reviews',
    standalone: true,
    imports: [FormsModule, ButtonModule, SelectModule, TableModule, TagModule, StarRating],
    template: `
        <div class="card">
            <div class="flex items-center justify-between mb-4">
                <h2 class="text-xl font-semibold m-0">Review moderation</h2>
                <p-select [options]="statuses" [(ngModel)]="status" (onChange)="reload()" appendTo="body"></p-select>
            </div>
            <p-table [value]="reviews()" [lazy]="true" (onLazyLoad)="load($event)" [paginator]="true" [rows]="pageSize"
                     [totalRecords]="total()" [loading]="loading()" dataKey="id">
                <ng-template #header>
                    <tr><th>Product</th><th>Author</th><th>Rating</th><th>Review</th><th style="width:11rem"></th></tr>
                </ng-template>
                <ng-template #body let-r>
                    <tr>
                        <td>{{ r.productName }}</td>
                        <td class="text-sm">{{ r.authorEmail }}</td>
                        <td><app-star-rating [average]="r.rating" [showCount]="false" /></td>
                        <td>
                            <div class="font-medium">{{ r.title }}</div>
                            <div class="text-sm text-muted-color line-clamp-2">{{ r.body }}</div>
                        </td>
                        <td>
                            @if (r.status === 'PENDING') {
                                <p-button label="Approve" size="small" severity="success" [text]="true" (onClick)="approve(r)" />
                                <p-button label="Reject" size="small" severity="danger" [text]="true" (onClick)="reject(r)" />
                            } @else {
                                <p-tag [value]="r.status" [severity]="r.status === 'APPROVED' ? 'success' : 'danger'" />
                            }
                        </td>
                    </tr>
                </ng-template>
                <ng-template #emptymessage><tr><td colspan="5" class="text-center text-muted-color py-8">No reviews.</td></tr></ng-template>
            </p-table>
        </div>
    `
})
export class AdminReviews implements OnInit {
    private readonly reviewService = inject(ReviewService);
    private readonly messages = inject(MessageService);

    readonly reviews = signal<AdminReviewResponse[]>([]);
    readonly total = signal(0);
    readonly loading = signal(false);
    readonly pageSize = 20;

    status = 'PENDING';
    readonly statuses = ['PENDING', 'APPROVED', 'REJECTED'];
    private page = 0;

    ngOnInit(): void {
        // p-table fires onLazyLoad on init.
    }

    load(event: TableLazyLoadEvent): void {
        this.page = Math.floor((event.first ?? 0) / this.pageSize);
        this.fetch();
    }

    reload(): void {
        this.page = 0;
        this.fetch();
    }

    private fetch(): void {
        this.loading.set(true);
        this.reviewService.adminList(this.status, this.page, this.pageSize).subscribe({
            next: (p) => { this.reviews.set(p.content); this.total.set(p.totalElements); this.loading.set(false); },
            error: () => this.loading.set(false)
        });
    }

    approve(r: AdminReviewResponse): void {
        this.reviewService.approve(r.id).subscribe(() => { this.messages.add({ severity: 'success', summary: 'Approved' }); this.fetch(); });
    }

    reject(r: AdminReviewResponse): void {
        this.reviewService.reject(r.id).subscribe(() => { this.messages.add({ severity: 'success', summary: 'Rejected' }); this.fetch(); });
    }
}
