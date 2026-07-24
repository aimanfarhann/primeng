import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '@/environments/environment';
import { CategoryResponse, CollectionRequest, CollectionResponse, HomepageResponse, Page, ProductBrowseQuery, ProductDetail, ProductRequest, ProductSummary, VariantRequest } from './catalog.models';

@Injectable({ providedIn: 'root' })
export class CatalogService {
    private readonly http = inject(HttpClient);
    private readonly api = environment.apiUrl;

    // ---- Public storefront ----

    browse(query: ProductBrowseQuery): Observable<Page<ProductSummary>> {
        let params = new HttpParams();
        if (query.q) params = params.set('q', query.q);
        if (query.categorySlug) params = params.set('categorySlug', query.categorySlug);
        if (query.minPrice != null) params = params.set('minPrice', query.minPrice);
        if (query.maxPrice != null) params = params.set('maxPrice', query.maxPrice);
        params = params.set('page', query.page ?? 0);
        params = params.set('size', query.size ?? 12);
        if (query.sort) params = params.set('sort', query.sort);
        return this.http.get<Page<ProductSummary>>(`${this.api}/products`, { params });
    }

    getBySlug(slug: string): Observable<ProductDetail> {
        return this.http.get<ProductDetail>(`${this.api}/products/${slug}`);
    }

    categories(): Observable<CategoryResponse[]> {
        return this.http.get<CategoryResponse[]>(`${this.api}/categories`);
    }

    // ---- Discovery ----

    autocomplete(q: string): Observable<string[]> {
        return this.http.get<string[]>(`${this.api}/products/autocomplete`, { params: new HttpParams().set('q', q) });
    }

    suggestion(q: string): Observable<{ suggestion: string | null }> {
        return this.http.get<{ suggestion: string | null }>(`${this.api}/products/suggestion`, { params: new HttpParams().set('q', q) });
    }

    related(slug: string): Observable<ProductSummary[]> {
        return this.http.get<ProductSummary[]>(`${this.api}/products/${slug}/related`);
    }

    boughtTogether(slug: string): Observable<ProductSummary[]> {
        return this.http.get<ProductSummary[]>(`${this.api}/products/${slug}/bought-together`);
    }

    homepage(): Observable<HomepageResponse> {
        return this.http.get<HomepageResponse>(`${this.api}/storefront/homepage`);
    }

    // ---- Admin collections ----

    adminCollections(): Observable<CollectionResponse[]> {
        return this.http.get<CollectionResponse[]>(`${this.api}/admin/collections`);
    }

    createCollection(request: CollectionRequest): Observable<CollectionResponse> {
        return this.http.post<CollectionResponse>(`${this.api}/admin/collections`, request);
    }

    updateCollection(id: string, request: CollectionRequest): Observable<CollectionResponse> {
        return this.http.patch<CollectionResponse>(`${this.api}/admin/collections/${id}`, request);
    }

    deleteCollection(id: string): Observable<void> {
        return this.http.delete<void>(`${this.api}/admin/collections/${id}`);
    }

    // ---- Admin ----

    adminList(page: number, size: number): Observable<Page<ProductSummary>> {
        const params = new HttpParams().set('page', page).set('size', size).set('sort', 'createdAt,desc');
        return this.http.get<Page<ProductSummary>>(`${this.api}/admin/products`, { params });
    }

    adminGet(id: string): Observable<ProductDetail> {
        return this.http.get<ProductDetail>(`${this.api}/admin/products/${id}`);
    }

    createProduct(request: ProductRequest): Observable<ProductDetail> {
        return this.http.post<ProductDetail>(`${this.api}/admin/products`, request);
    }

    updateProduct(id: string, request: ProductRequest): Observable<ProductDetail> {
        return this.http.patch<ProductDetail>(`${this.api}/admin/products/${id}`, request);
    }

    deleteProduct(id: string): Observable<void> {
        return this.http.delete<void>(`${this.api}/admin/products/${id}`);
    }

    addVariant(productId: string, request: VariantRequest): Observable<ProductDetail> {
        return this.http.post<ProductDetail>(`${this.api}/admin/products/${productId}/variants`, request);
    }

    updateVariant(productId: string, variantId: string, request: VariantRequest): Observable<ProductDetail> {
        return this.http.patch<ProductDetail>(`${this.api}/admin/products/${productId}/variants/${variantId}`, request);
    }

    deleteVariant(productId: string, variantId: string): Observable<ProductDetail> {
        return this.http.delete<ProductDetail>(`${this.api}/admin/products/${productId}/variants/${variantId}`);
    }

    addImage(productId: string, url: string, altText: string, primary: boolean): Observable<ProductDetail> {
        return this.http.post<ProductDetail>(`${this.api}/admin/products/${productId}/images`, { url, altText, primary });
    }
}
