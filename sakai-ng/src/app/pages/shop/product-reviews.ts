import { Component, OnInit, effect, inject, input, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { RatingModule } from 'primeng/rating';
import { TagModule } from 'primeng/tag';
import { TextareaModule } from 'primeng/textarea';
import { AuthService } from '@/app/core/auth/auth.service';
import { RatingSummary, ReviewResponse, ReviewService } from '@/app/core/review/review.service';
import { StarRating } from '@/app/shared/star-rating';

/**
 * Product reviews section: rating summary + breakdown bars, a write-review form
 * for signed-in users (verified-purchase enforced server-side), and the approved
 * review list.
 */
@Component({
    selector: 'app-product-reviews',
    standalone: true,
    imports: [CommonModule, FormsModule, ButtonModule, InputTextModule, RatingModule, TagModule, TextareaModule, StarRating],
    template: `
        <div class="card">
            <h2 class="text-xl font-semibold mb-4">Ratings & reviews</h2>

            @if (summary(); as s) {
                <div class="flex flex-col sm:flex-row gap-6 mb-6">
                    <div class="text-center">
                        <div class="text-4xl font-bold">{{ s.average ? (s.average | number: '1.1-1') : '—' }}</div>
                        <app-star-rating [average]="s.average" [count]="s.count" />
                    </div>
                    <div class="flex-1">
                        @for (star of [5, 4, 3, 2, 1]; track star) {
                            <div class="flex items-center gap-2 text-xs mb-1">
                                <span class="w-6">{{ star }}★</span>
                                <div class="flex-1 h-2 bg-surface-200 dark:bg-surface-700 rounded">
                                    <div class="h-2 bg-amber-400 rounded" [style.width.%]="pct(s, star)"></div>
                                </div>
                                <span class="w-8 text-right text-muted-color">{{ s.breakdown[star] || 0 }}</span>
                            </div>
                        }
                    </div>
                </div>
            }

            @if (isLoggedIn()) {
                <div class="mb-6 p-4 rounded-border bg-surface-50 dark:bg-surface-800">
                    <div class="font-medium mb-2">Write a review</div>
                    <p-rating [(ngModel)]="newRating" class="mb-2 block" />
                    <input pInputText class="w-full mb-2" [(ngModel)]="newTitle" placeholder="Title" />
                    <textarea pTextarea class="w-full mb-2" rows="3" [(ngModel)]="newBody" placeholder="Share your experience"></textarea>
                    <p-button label="Submit review" icon="pi pi-send" [loading]="submitting()" [disabled]="!newRating" (onClick)="submit()" />
                    <p class="text-xs text-muted-color mt-2">Reviews are visible after moderation. Only verified purchasers can review.</p>
                </div>
            } @else {
                <p class="text-sm text-muted-color mb-6">Sign in and purchase this product to leave a review.</p>
            }

            @if (reviews().length) {
                @for (r of reviews(); track r.id) {
                    <div class="py-3 border-b border-surface-100 dark:border-surface-800">
                        <div class="flex items-center gap-2 flex-wrap">
                            <app-star-rating [average]="r.rating" [showCount]="false" />
                            @if (r.title) { <span class="font-medium">{{ r.title }}</span> }
                            <p-tag value="Verified purchase" severity="success" styleClass="text-xs" />
                        </div>
                        @if (r.body) { <p class="text-sm mt-1">{{ r.body }}</p> }
                        <span class="text-xs text-muted-color">{{ r.authorName }} · {{ r.createdAt | date: 'mediumDate' }}</span>
                    </div>
                }
            } @else {
                <p class="text-sm text-muted-color">No reviews yet.</p>
            }
        </div>
    `
})
export class ProductReviews implements OnInit {
    private readonly reviewService = inject(ReviewService);
    private readonly auth = inject(AuthService);
    private readonly messages = inject(MessageService);

    readonly productId = input.required<string>();

    readonly summary = signal<RatingSummary | null>(null);
    readonly reviews = signal<ReviewResponse[]>([]);
    readonly submitting = signal(false);

    newRating = 0;
    newTitle = '';
    newBody = '';

    constructor() {
        // Reload whenever the bound product changes.
        effect(() => {
            const id = this.productId();
            if (id) {
                this.load(id);
            }
        });
    }

    ngOnInit(): void {
        // effect handles the initial load once the input resolves.
    }

    isLoggedIn(): boolean {
        return this.auth.isAuthenticated();
    }

    pct(summary: RatingSummary, star: number): number {
        return summary.count ? ((summary.breakdown[star] || 0) / summary.count) * 100 : 0;
    }

    submit(): void {
        this.submitting.set(true);
        this.reviewService.create(this.productId(), { rating: this.newRating, title: this.newTitle, body: this.newBody }).subscribe({
            next: () => {
                this.submitting.set(false);
                this.newRating = 0;
                this.newTitle = '';
                this.newBody = '';
                this.messages.add({ severity: 'success', summary: 'Thanks!', detail: 'Your review is awaiting moderation.' });
                this.load(this.productId());
            },
            error: () => this.submitting.set(false) // 403/409 surfaced by the global error interceptor
        });
    }

    private load(productId: string): void {
        this.reviewService.summary(productId).subscribe((s) => this.summary.set(s));
        this.reviewService.listForProduct(productId).subscribe((page) => this.reviews.set(page.content));
    }
}
