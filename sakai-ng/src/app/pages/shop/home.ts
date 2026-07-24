import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { AutoCompleteModule, AutoCompleteCompleteEvent } from 'primeng/autocomplete';
import { ButtonModule } from 'primeng/button';
import { CatalogService } from '@/app/core/catalog/catalog.service';
import { CollectionResponse, HomepageResponse } from '@/app/core/catalog/catalog.models';
import { SeoService } from '@/app/core/seo/seo.service';
import { ProductStrip } from './product-strip';

/** Server-driven merchandised storefront home: hero, featured collections, best sellers, new arrivals. */
@Component({
    selector: 'app-home',
    standalone: true,
    imports: [FormsModule, RouterModule, AutoCompleteModule, ButtonModule, ProductStrip],
    template: `
        <div class="min-h-screen bg-surface-50 dark:bg-surface-950">
            <header class="flex items-center justify-between px-6 py-4 bg-surface-0 dark:bg-surface-900 border-b border-surface-200 dark:border-surface-800">
                <a routerLink="/shop" class="text-2xl font-bold text-primary">Sakai Shop</a>
                <div class="flex items-center gap-2">
                    <p-autocomplete [(ngModel)]="query" [suggestions]="suggestions()" (completeMethod)="complete($event)"
                                    (onSelect)="go($event.value)" (keyup.enter)="go(query)" placeholder="Search products" [minLength]="1" />
                    <a routerLink="/shop/wishlist"><p-button icon="pi pi-heart" [text]="true" /></a>
                    <a routerLink="/shop/cart"><p-button icon="pi pi-shopping-cart" [text]="true" /></a>
                </div>
            </header>

            <div class="max-w-6xl mx-auto p-6">
                @if (data(); as d) {
                    @if (d.hero; as hero) {
                        <div class="card mb-8 flex flex-col md:flex-row items-center gap-6 bg-primary/5">
                            @if (hero.heroImage) {
                                <img [src]="hero.heroImage" [alt]="hero.name" class="w-full md:w-64 h-48 object-cover rounded-border" />
                            }
                            <div class="flex-1">
                                <h1 class="text-3xl font-bold mb-2">{{ hero.name }}</h1>
                                @if (hero.description) { <p class="text-muted-color mb-4">{{ hero.description }}</p> }
                                <a routerLink="/shop/products"><p-button label="Shop all products" icon="pi pi-arrow-right" /></a>
                            </div>
                        </div>
                    } @else {
                        <div class="card mb-8 flex items-center justify-between">
                            <div><h1 class="text-2xl font-bold m-0">Welcome to Sakai Shop</h1></div>
                            <a routerLink="/shop/products"><p-button label="Shop all products" icon="pi pi-arrow-right" /></a>
                        </div>
                    }

                    <app-product-strip title="Best sellers" [products]="d.bestSellers" />
                    <app-product-strip title="New arrivals" [products]="d.newArrivals" />
                    @for (collection of featured(d); track collection.id) {
                        <app-product-strip [title]="collection.name" [products]="collection.products" />
                    }
                }
            </div>
        </div>
    `
})
export class Home implements OnInit {
    private readonly catalog = inject(CatalogService);
    private readonly router = inject(Router);
    private readonly seo = inject(SeoService);

    readonly data = signal<HomepageResponse | null>(null);
    readonly suggestions = signal<string[]>([]);
    query = '';

    ngOnInit(): void {
        this.seo.setPage({
            title: 'Sakai Store — Electronics, Audio & Accessories',
            description: 'Discover best sellers, new arrivals and curated collections at Sakai Store. Fast checkout and easy returns.',
            canonicalPath: '/shop'
        });
        this.catalog.homepage().subscribe((d) => this.data.set(d));
    }

    complete(event: AutoCompleteCompleteEvent): void {
        this.catalog.autocomplete(event.query).subscribe((s) => this.suggestions.set(s));
    }

    go(term: string | undefined): void {
        const q = (term ?? '').trim();
        this.router.navigate(['/shop/products'], { queryParams: q ? { q } : {} });
    }

    /** Collections beyond the hero, that actually have products. */
    featured(d: HomepageResponse): CollectionResponse[] {
        const heroId = d.hero?.id;
        return d.collections.filter((c) => c.id !== heroId && c.products.length > 0);
    }
}
