import { Component, input } from '@angular/core';
import { RouterModule } from '@angular/router';
import { ProductSummary } from '@/app/core/catalog/catalog.models';
import { ReviewResponse } from '@/app/core/review/review.service';

/** An approved review, shown against the product it was left on. */
export interface ReviewOnProduct {
    product: ProductSummary;
    review: ReviewResponse;
}

/**
 * One customer review. Every review the API returns has cleared the
 * verified-purchaser gate, so the badge is a fact about the data rather than a
 * decoration — it is stated once, plainly, and not repeated as a graphic.
 */
@Component({
    selector: 'app-review-note',
    standalone: true,
    imports: [RouterModule],
    template: `
        <figure class="surface note">
            <p class="note__score" [attr.aria-label]="entry().review.rating + ' out of 5'">
                <span aria-hidden="true">{{ entry().review.rating }}</span>
                <span class="note__score-of" aria-hidden="true">/5</span>
            </p>
            @if (entry().review.title) {
                <h3 class="note__title">{{ entry().review.title }}</h3>
            }
            <blockquote class="note__body">{{ entry().review.body }}</blockquote>
            <figcaption class="note__by">
                <span class="note__author">{{ entry().review.authorName }}</span>
                @if (entry().review.verifiedPurchase) {
                    <span class="note__verified label">Verified purchase</span>
                }
                <a class="note__product" [routerLink]="['/shop', entry().product.slug]"> on {{ entry().product.name }} </a>
            </figcaption>
        </figure>
    `,
    styles: `
        .note {
            margin: 0;
            padding: 1.25rem;
        }

        .note__score {
            margin: 0 0 0.75rem;
            font-family: var(--utility);
            font-size: 1.75rem;
            font-weight: 500;
            font-variant-numeric: tabular-nums;
            line-height: 1;
            color: var(--stamp);
        }

        .note__score-of {
            font-size: 0.875rem;
            color: var(--muted);
        }

        .note__title {
            margin: 0 0 0.5rem;
            font-family: var(--display);
            font-size: 1.0625rem;
            font-variation-settings:
                'wdth' 92,
                'wght' 700;
            line-height: 1.25;
            color: var(--ink);
        }

        .note__body {
            margin: 0 0 1rem;
            font-family: var(--body);
            font-size: 0.9375rem;
            line-height: 1.6;
            color: var(--ink);
        }

        .note__by {
            display: flex;
            flex-wrap: wrap;
            align-items: baseline;
            gap: 0.5rem;
            margin-top: auto;
            padding-top: 0.75rem;
            border-top: 2px solid var(--rule);
        }

        .note__author {
            font-family: var(--body);
            font-size: 0.875rem;
            font-weight: 600;
            line-height: 1.4;
            color: var(--ink);
        }

        .note__product {
            flex-basis: 100%;
            font-family: var(--body);
            font-size: 0.8125rem;
            line-height: 1.4;
            color: var(--muted);
            text-decoration: none;
            border-bottom: 1px solid var(--rule);
            align-self: flex-start;
        }

        .note__product:hover {
            color: var(--stamp);
            border-bottom-color: var(--stamp);
        }
    `
})
export class ReviewNote {
    readonly entry = input.required<ReviewOnProduct>();
}
