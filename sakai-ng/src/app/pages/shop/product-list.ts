import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { InputNumberModule } from 'primeng/inputnumber';
import { InputTextModule } from 'primeng/inputtext';
import { PaginatorModule, PaginatorState } from 'primeng/paginator';
import { SelectModule } from 'primeng/select';
import { TagModule } from 'primeng/tag';
import { AuthService } from '@/app/core/auth/auth.service';
import { CatalogService } from '@/app/core/catalog/catalog.service';
import { CategoryResponse, ProductSummary } from '@/app/core/catalog/catalog.models';
import { CartService } from '@/app/core/cart/cart.service';
import { SeoService } from '@/app/core/seo/seo.service';
import { PricePipe } from '@/app/shared/price.pipe';
import { StarRating } from '@/app/shared/star-rating';

@Component({
    selector: 'app-product-list',
    standalone: true,
    imports: [FormsModule, RouterModule, ButtonModule, InputTextModule, InputNumberModule, SelectModule, PaginatorModule, TagModule, PricePipe, StarRating],
    template: `
        <div class="min-h-screen bg-surface-50 dark:bg-surface-950">
            <!-- Storefront header (minimal chrome) -->
            <header class="flex items-center justify-between px-6 py-4 bg-surface-0 dark:bg-surface-900 border-b border-surface-200 dark:border-surface-800">
                <a routerLink="/shop" class="text-2xl font-bold text-primary">Sakai Shop</a>
                <div class="flex items-center gap-4">
                    <a routerLink="/shop/cart" class="relative text-muted-color hover:text-primary" aria-label="Cart">
                        <i class="pi pi-shopping-cart text-xl"></i>
                        @if (cart.itemCount() > 0) {
                            <span class="absolute -top-2 -right-2 bg-primary text-primary-contrast text-xs rounded-full w-5 h-5 flex items-center justify-center">{{ cart.itemCount() }}</span>
                        }
                    </a>
                    <a routerLink="/" class="text-muted-color hover:text-primary"><i class="pi pi-th-large"></i> Dashboard</a>
                    @if (authService.isAuthenticated()) {
                        <span class="text-muted-color">Hi, {{ authService.currentUser()?.name }}</span>
                    } @else {
                        <a routerLink="/auth/login"><p-button label="Sign in" icon="pi pi-user" size="small" [outlined]="true" /></a>
                    }
                </div>
            </header>

            <div class="flex flex-col lg:flex-row gap-6 p-6 max-w-7xl mx-auto">
                <!-- Filter sidebar -->
                <aside class="w-full lg:w-72 shrink-0">
                    <div class="card">
                        <h3 class="font-semibold mb-4">Filters</h3>
                        <label class="block text-sm font-medium mb-1">Search</label>
                        <input pInputText class="w-full mb-4" placeholder="Search products…" [(ngModel)]="search" (keyup.enter)="applyFilters()" />

                        <label class="block text-sm font-medium mb-1">Category</label>
                        <p-select class="w-full mb-4" [options]="categoryOptions()" [(ngModel)]="selectedCategory" placeholder="All categories" [showClear]="true" (onChange)="applyFilters()" optionLabel="label" optionValue="value" appendTo="body" styleClass="w-full"></p-select>

                        <label class="block text-sm font-medium mb-1">Price range (RM)</label>
                        <div class="flex items-center gap-2 mb-4">
                            <p-inputnumber [(ngModel)]="minPrice" placeholder="Min" [min]="0" styleClass="w-full" />
                            <span>–</span>
                            <p-inputnumber [(ngModel)]="maxPrice" placeholder="Max" [min]="0" styleClass="w-full" />
                        </div>

                        <p-button label="Apply" icon="pi pi-filter" styleClass="w-full mb-2" (onClick)="applyFilters()" />
                        <p-button label="Reset" icon="pi pi-times" [text]="true" styleClass="w-full" (onClick)="reset()" />
                    </div>
                </aside>

                <!-- Product grid -->
                <main class="flex-1">
                    <div class="flex items-center justify-between mb-4">
                        <span class="text-muted-color">{{ totalElements() }} products</span>
                        <p-select [options]="sortOptions" [(ngModel)]="sort" (onChange)="applyFilters()" optionLabel="label" optionValue="value" appendTo="body"></p-select>
                    </div>

                    @if (loading()) {
                        <div class="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-4">
                            @for (i of [1,2,3,4,5,6]; track i) {
                                <div class="card animate-pulse h-72"></div>
                            }
                        </div>
                    } @else if (products().length === 0) {
                        <div class="card text-center text-muted-color py-16">
                            <i class="pi pi-inbox text-4xl mb-3 block"></i>
                            No products match your filters.
                        </div>
                    } @else {
                        <div class="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-4">
                            @for (product of products(); track product.id) {
                                <div class="card flex flex-col cursor-pointer hover:shadow-lg transition-shadow" (click)="open(product)">
                                    <div class="aspect-square rounded-border overflow-hidden bg-surface-100 dark:bg-surface-800 mb-3 flex items-center justify-center">
                                        @if (product.primaryImageUrl) {
                                            <img [src]="product.primaryImageUrl" [alt]="product.name" class="w-full h-full object-cover" />
                                        } @else {
                                            <i class="pi pi-image text-4xl text-muted-color"></i>
                                        }
                                    </div>
                                    <span class="text-xs text-muted-color">{{ product.brand }}</span>
                                    <span class="font-medium mb-1 line-clamp-2">{{ product.name }}</span>
                                    <app-star-rating class="mb-2" [average]="product.ratingAverage" [count]="product.ratingCount" />
                                    <div class="mt-auto flex items-center justify-between">
                                        <span class="text-lg font-semibold text-primary">{{ product.minPrice | price }}</span>
                                        <p-button label="View" size="small" (onClick)="open(product); $event.stopPropagation()" />
                                    </div>
                                </div>
                            }
                        </div>

                        <p-paginator [rows]="size" [totalRecords]="totalElements()" [first]="page() * size" (onPageChange)="onPage($event)" styleClass="mt-6" />
                    }
                </main>
            </div>
        </div>
    `
})
export class ProductList implements OnInit {
    private readonly catalog = inject(CatalogService);
    private readonly router = inject(Router);
    private readonly route = inject(ActivatedRoute);
    private readonly seo = inject(SeoService);
    readonly authService = inject(AuthService);
    readonly cart = inject(CartService);

    readonly products = signal<ProductSummary[]>([]);
    readonly totalElements = signal(0);
    readonly loading = signal(false);
    readonly page = signal(0);
    readonly size = 12;
    readonly categoryOptions = signal<{ label: string; value: string }[]>([]);

    search = '';
    selectedCategory: string | null = null;
    minPrice: number | null = null;
    maxPrice: number | null = null;
    sort = 'createdAt,desc';

    readonly sortOptions = [
        { label: 'Newest', value: 'createdAt,desc' },
        { label: 'Top rated', value: 'ratingAverage,desc' },
        { label: 'Price: low to high', value: 'minPrice,asc' },
        { label: 'Price: high to low', value: 'minPrice,desc' },
        { label: 'Name: A–Z', value: 'name,asc' }
    ];

    ngOnInit(): void {
        this.catalog.categories().subscribe((categories: CategoryResponse[]) => {
            this.categoryOptions.set(categories.map((c) => ({ label: c.name, value: c.slug })));
        });
        this.search = this.route.snapshot.queryParamMap.get('q') ?? '';
        this.selectedCategory = this.route.snapshot.queryParamMap.get('categorySlug');
        this.applySeo();
        this.cart.load();
        this.load();
    }

    private applySeo(): void {
        const title = this.search
            ? `Search: ${this.search} — Sakai Store`
            : this.selectedCategory
              ? `${this.selectedCategory} — Sakai Store`
              : 'Shop all products — Sakai Store';
        this.seo.setPage({
            title,
            description: 'Browse the Sakai Store catalogue. Filter by category and price, sort by rating or price, and search by keyword.',
            canonicalPath: '/shop/products'
        });
    }

    applyFilters(): void {
        this.page.set(0);
        this.load();
    }

    reset(): void {
        this.search = '';
        this.selectedCategory = null;
        this.minPrice = null;
        this.maxPrice = null;
        this.sort = 'createdAt,desc';
        this.applyFilters();
    }

    onPage(event: PaginatorState): void {
        this.page.set(event.page ?? 0);
        this.load();
    }

    open(product: ProductSummary): void {
        this.router.navigate(['/shop', product.slug]);
    }

    private load(): void {
        this.loading.set(true);
        this.catalog
            .browse({
                q: this.search || undefined,
                categorySlug: this.selectedCategory || undefined,
                minPrice: this.minPrice ?? undefined,
                maxPrice: this.maxPrice ?? undefined,
                page: this.page(),
                size: this.size,
                sort: this.sort
            })
            .subscribe({
                next: (result) => {
                    this.products.set(result.content);
                    this.totalElements.set(result.totalElements);
                    this.loading.set(false);
                },
                error: () => this.loading.set(false)
            });
    }
}
