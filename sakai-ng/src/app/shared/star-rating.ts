import { Component, computed, input } from '@angular/core';

/**
 * Display-only star rating: rounds the average to whole stars and optionally
 * shows the review count. Reused on product cards and the detail page.
 */
@Component({
    selector: 'app-star-rating',
    standalone: true,
    template: `
        <span class="inline-flex items-center gap-0.5 text-amber-400">
            @for (i of stars; track i) {
                <i class="pi text-sm" [class.pi-star-fill]="i <= rounded()" [class.pi-star]="i > rounded()"></i>
            }
            @if (showCount()) {
                <span class="text-muted-color text-xs ml-1">{{ count() ? '(' + count() + ')' : 'No reviews' }}</span>
            }
        </span>
    `
})
export class StarRating {
    readonly average = input(0);
    readonly count = input(0);
    readonly showCount = input(true);

    readonly stars = [1, 2, 3, 4, 5];
    readonly rounded = computed(() => Math.round(this.average()));
}
