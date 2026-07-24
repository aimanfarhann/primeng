import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { SeoService } from '@/app/core/seo/seo.service';
import { MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { TagModule } from 'primeng/tag';
import { AuthService } from '@/app/core/auth/auth.service';
import { CatalogService } from '@/app/core/catalog/catalog.service';
import { ProductDetail as ProductDetailModel, VariantResponse } from '@/app/core/catalog/catalog.models';
import { CartService } from '@/app/core/cart/cart.service';
import { RecoveryService } from '@/app/core/recovery/recovery.service';
import { PricePipe } from '@/app/shared/price.pipe';
import { StarRating } from '@/app/shared/star-rating';
import { ProductReviews } from './product-reviews';
import { ProductStrip } from './product-strip';
import { ProductSummary } from '@/app/core/catalog/catalog.models';
import { recordRecentlyViewed } from './recently-viewed';

@Component({
    selector: 'app-product-detail',
    standalone: true,
    imports: [FormsModule, RouterModule, ButtonModule, InputTextModule, TagModule, PricePipe, StarRating, ProductReviews, ProductStrip],
    template: `
        <div class="min-h-screen bg-surface-50 dark:bg-surface-950">
            <header class="flex items-center justify-between px-6 py-4 bg-surface-0 dark:bg-surface-900 border-b border-surface-200 dark:border-surface-800">
                <a routerLink="/shop" class="text-2xl font-bold text-primary">Sakai Shop</a>
                <a routerLink="/shop" class="text-muted-color hover:text-primary"><i class="pi pi-arrow-left"></i> Back to shop</a>
            </header>

            @if (loading()) {
                <div class="max-w-6xl mx-auto p-6"><div class="card h-96 animate-pulse"></div></div>
            } @else if (product(); as p) {
                <div class="max-w-6xl mx-auto p-6 grid grid-cols-1 md:grid-cols-2 gap-8">
                    <div class="card aspect-square flex items-center justify-center overflow-hidden">
                        @if (currentImage()) {
                            <img [src]="currentImage()" [alt]="p.name" class="w-full h-full object-cover rounded-border" />
                        } @else {
                            <i class="pi pi-image text-6xl text-muted-color"></i>
                        }
                    </div>

                    <div>
                        <span class="text-muted-color">{{ p.brand }}</span>
                        <h1 class="text-3xl font-bold mb-1">{{ p.name }}</h1>
                        <app-star-rating class="block mb-2" [average]="p.ratingAverage" [count]="p.ratingCount" />
                        @if (p.categoryName) {
                            <p-tag [value]="p.categoryName" severity="secondary" styleClass="mb-4" />
                        }
                        <div class="text-3xl font-semibold text-primary my-4">{{ (selectedVariant()?.price ?? p.minPrice) | price }}</div>
                        <p class="text-muted-color mb-6">{{ p.description }}</p>

                        @for (attr of attributeKeys(); track attr) {
                            <div class="mb-4">
                                <label class="block text-sm font-medium mb-2">{{ attr }}</label>
                                <div class="flex flex-wrap gap-2">
                                    @for (value of attributeValues(attr); track value) {
                                        <button
                                            type="button"
                                            class="px-4 py-2 rounded-border border transition-colors"
                                            [class.border-primary]="selectedAttrs()[attr] === value"
                                            [class.bg-primary]="selectedAttrs()[attr] === value"
                                            [class.text-primary-contrast]="selectedAttrs()[attr] === value"
                                            [class.border-surface-300]="selectedAttrs()[attr] !== value"
                                            (click)="selectAttr(attr, value)"
                                        >
                                            {{ value }}
                                        </button>
                                    }
                                </div>
                            </div>
                        }

                        <div class="flex items-center gap-3 my-4">
                            @if (selectedVariant()) {
                                <p-tag value="Available" severity="success" icon="pi pi-check" />
                                <span class="text-muted-color text-sm">SKU: {{ selectedVariant()?.sku }}</span>
                            } @else {
                                <p-tag value="Select options" severity="warn" />
                            }
                        </div>

                        <div class="flex gap-3 items-center flex-wrap">
                            @if (selectedVariant() && selectedVariant()!.available > 0) {
                                <p-button label="Add to cart" icon="pi pi-shopping-cart" [loading]="adding()" (onClick)="addToCart()" />
                            } @else if (selectedVariant()) {
                                @if (isLoggedIn()) {
                                    <p-button label="Notify me when in stock" icon="pi pi-bell" [outlined]="true" (onClick)="notifyMe()" />
                                } @else {
                                    <input pInputText [(ngModel)]="notifyEmail" placeholder="Email for restock alert" />
                                    <p-button label="Notify me" icon="pi pi-bell" [outlined]="true" [disabled]="!notifyEmail" (onClick)="notifyMe()" />
                                }
                            } @else {
                                <p-button label="Add to cart" icon="pi pi-shopping-cart" [disabled]="true" />
                            }
                            @if (isLoggedIn() && selectedVariant()) {
                                <p-button [icon]="wishlisted() ? 'pi pi-heart-fill' : 'pi pi-heart'" [rounded]="true" [text]="true" severity="danger" (onClick)="toggleWishlist()" />
                            }
                            <a routerLink="/shop/cart"><p-button label="View cart" icon="pi pi-shopping-bag" [outlined]="true" /></a>
                        </div>
                        @if (added()) {
                            <div class="mt-3 text-green-600 dark:text-green-400"><i class="pi pi-check"></i> Added to cart.</div>
                        }
                        @if (notifySent()) {
                            <div class="mt-3 text-green-600 dark:text-green-400"><i class="pi pi-check"></i> We'll email you when it's back in stock.</div>
                        }
                    </div>
                </div>
                <div class="max-w-6xl mx-auto px-6 pb-6">
                    <app-product-strip title="Frequently bought together" [products]="boughtTogether()" />
                    <app-product-strip title="You may also like" [products]="related()" />
                    <app-product-reviews [productId]="p.id" />
                </div>
            } @else {
                <div class="max-w-6xl mx-auto p-6"><div class="card text-center py-16 text-muted-color">Product not found. <a routerLink="/shop" class="text-primary">Back to shop</a></div></div>
            }
        </div>
    `
})
export class ProductDetail implements OnInit, OnDestroy {
    private readonly catalog = inject(CatalogService);
    private readonly cart = inject(CartService);
    private readonly recovery = inject(RecoveryService);
    private readonly auth = inject(AuthService);
    private readonly messages = inject(MessageService);
    private readonly route = inject(ActivatedRoute);
    private readonly seo = inject(SeoService);

    readonly product = signal<ProductDetailModel | null>(null);
    readonly loading = signal(true);
    readonly selectedAttrs = signal<Record<string, string>>({});
    readonly added = signal(false);
    readonly adding = signal(false);
    readonly notifySent = signal(false);
    readonly wishlistedIds = signal<Set<string>>(new Set());
    readonly related = signal<ProductSummary[]>([]);
    readonly boughtTogether = signal<ProductSummary[]>([]);
    notifyEmail = '';

    readonly attributeKeys = computed(() => {
        const variants = this.product()?.variants ?? [];
        const keys = new Set<string>();
        variants.forEach((v) => Object.keys(v.attributes ?? {}).forEach((k) => keys.add(k)));
        return [...keys];
    });

    readonly selectedVariant = computed<VariantResponse | null>(() => {
        const variants = this.product()?.variants ?? [];
        const selected = this.selectedAttrs();
        const keys = this.attributeKeys();
        if (keys.length === 0) {
            return variants[0] ?? null;
        }
        if (keys.some((k) => !selected[k])) {
            return null;
        }
        return variants.find((v) => keys.every((k) => v.attributes[k] === selected[k])) ?? null;
    });

    readonly currentImage = computed(() => {
        const images = this.product()?.images ?? [];
        return images.find((i) => i.primary)?.url ?? images[0]?.url ?? null;
    });

    readonly wishlisted = computed(() => {
        const variant = this.selectedVariant();
        return variant ? this.wishlistedIds().has(variant.id) : false;
    });

    isLoggedIn(): boolean {
        return this.auth.isAuthenticated();
    }

    notifyMe(): void {
        const variant = this.selectedVariant();
        if (!variant) {
            return;
        }
        const email = this.isLoggedIn() ? undefined : this.notifyEmail.trim();
        this.recovery.subscribeStockAlert(variant.id, email).subscribe(() => {
            this.notifySent.set(true);
            this.notifyEmail = '';
        });
    }

    toggleWishlist(): void {
        const variant = this.selectedVariant();
        if (!variant) {
            return;
        }
        const ids = new Set(this.wishlistedIds());
        if (ids.has(variant.id)) {
            this.recovery.removeFromWishlist(variant.id).subscribe(() => {
                ids.delete(variant.id);
                this.wishlistedIds.set(ids);
            });
        } else {
            this.recovery.addToWishlist(variant.id).subscribe(() => {
                ids.add(variant.id);
                this.wishlistedIds.set(ids);
                this.messages.add({ severity: 'success', summary: 'Saved to wishlist' });
            });
        }
    }

    ngOnInit(): void {
        const slug = this.route.snapshot.paramMap.get('slug') ?? '';
        this.catalog.getBySlug(slug).subscribe({
            next: (product) => {
                this.product.set(product);
                this.loading.set(false);
                recordRecentlyViewed(product.slug);
                this.applySeo(product);
                this.catalog.related(slug).subscribe((r) => this.related.set(r));
                this.catalog.boughtTogether(slug).subscribe((b) => this.boughtTogether.set(b));
            },
            error: () => this.loading.set(false)
        });
        if (this.isLoggedIn()) {
            this.recovery.wishlist().subscribe((items) => this.wishlistedIds.set(new Set(items.map((i) => i.variantId))));
        }
    }

    ngOnDestroy(): void {
        this.seo.clearJsonLd('product');
    }

    /** Title/description/canonical plus Product JSON-LD (name, image, sku, offer, rating). */
    private applySeo(product: ProductDetailModel): void {
        const canonicalPath = `/shop/${product.slug}`;
        const price = product.variants[0]?.price ?? product.minPrice ?? 0;
        const inStock = product.variants.some((v) => v.available > 0);
        this.seo.setPage({
            title: `${product.name} — Sakai Store`,
            description: (product.description ?? `Buy ${product.name} at Sakai Store.`).slice(0, 160),
            canonicalPath,
            ogType: 'product'
        });
        const jsonLd: Record<string, unknown> = {
            '@context': 'https://schema.org',
            '@type': 'Product',
            name: product.name,
            description: product.description ?? '',
            sku: product.variants[0]?.sku ?? '',
            brand: { '@type': 'Brand', name: product.brand ?? 'Sakai Store' },
            offers: {
                '@type': 'Offer',
                priceCurrency: 'MYR',
                price: Number(price).toFixed(2),
                availability: inStock ? 'https://schema.org/InStock' : 'https://schema.org/OutOfStock'
            }
        };
        const image = this.currentImage();
        if (image) {
            jsonLd['image'] = image;
        }
        if (product.ratingCount > 0) {
            jsonLd['aggregateRating'] = {
                '@type': 'AggregateRating',
                ratingValue: product.ratingAverage,
                reviewCount: product.ratingCount
            };
        }
        this.seo.setJsonLd('product', jsonLd);
    }

    attributeValues(attr: string): string[] {
        const values = new Set<string>();
        (this.product()?.variants ?? []).forEach((v) => {
            if (v.attributes[attr]) {
                values.add(v.attributes[attr]);
            }
        });
        return [...values];
    }

    selectAttr(attr: string, value: string): void {
        this.selectedAttrs.update((current) => ({ ...current, [attr]: value }));
        this.added.set(false);
    }

    addToCart(): void {
        const variant = this.selectedVariant();
        if (!variant) {
            return;
        }
        this.adding.set(true);
        this.cart.addItem(variant.id, 1).subscribe({
            next: () => {
                this.adding.set(false);
                this.added.set(true);
            },
            error: () => this.adding.set(false)
        });
    }
}
