import { Component, input } from '@angular/core';
import { RouterModule } from '@angular/router';
import { ProductSummary } from '@/app/core/catalog/catalog.models';
import { PricePipe } from '@/app/shared/price.pipe';
import { StarRating } from '@/app/shared/star-rating';

/** A titled horizontal row of product cards. Reused for related, bought-together, and homepage rows. */
@Component({
    selector: 'app-product-strip',
    standalone: true,
    imports: [RouterModule, PricePipe, StarRating],
    template: `
        @if (products().length) {
            <section class="mb-8">
                <h2 class="text-lg font-semibold mb-3">{{ title() }}</h2>
                <div class="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-4 gap-4">
                    @for (product of products(); track product.id) {
                        <a [routerLink]="['/shop', product.slug]" class="card flex flex-col hover:shadow-lg transition-shadow no-underline text-inherit">
                            <div class="aspect-square rounded-border overflow-hidden bg-surface-100 dark:bg-surface-800 mb-2 flex items-center justify-center">
                                @if (product.primaryImageUrl) {
                                    <img [src]="product.primaryImageUrl" [alt]="product.name" class="w-full h-full object-cover" />
                                } @else {
                                    <i class="pi pi-image text-3xl text-muted-color"></i>
                                }
                            </div>
                            <span class="text-sm font-medium line-clamp-2">{{ product.name }}</span>
                            <app-star-rating class="my-1" [average]="product.ratingAverage" [count]="product.ratingCount" />
                            <span class="text-primary font-semibold mt-auto">{{ product.minPrice | price }}</span>
                        </a>
                    }
                </div>
            </section>
        }
    `
})
export class ProductStrip {
    readonly title = input.required<string>();
    readonly products = input.required<ProductSummary[]>();
}
