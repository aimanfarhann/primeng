export interface Page<T> {
    content: T[];
    totalElements: number;
    totalPages: number;
    number: number;
    size: number;
}

export interface CategoryResponse {
    id: string;
    name: string;
    slug: string;
    parentId: string | null;
    sortOrder: number;
    active: boolean;
}

export interface VariantResponse {
    id: string;
    sku: string;
    attributes: Record<string, string>;
    price: number;
    compareAtPrice: number | null;
    weightGrams: number;
    active: boolean;
    available: number;
}

export interface ImageResponse {
    id: string;
    variantId: string | null;
    url: string;
    altText: string;
    sortOrder: number;
    primary: boolean;
}

export interface ProductSummary {
    id: string;
    name: string;
    slug: string;
    brand: string;
    minPrice: number | null;
    status: string;
    primaryImageUrl: string | null;
    ratingAverage: number;
    ratingCount: number;
}

export interface ProductDetail {
    id: string;
    name: string;
    slug: string;
    description: string;
    categoryId: string | null;
    categoryName: string | null;
    brand: string;
    status: string;
    minPrice: number | null;
    publishedAt: string | null;
    ratingAverage: number;
    ratingCount: number;
    variants: VariantResponse[];
    images: ImageResponse[];
}

export interface ProductRequest {
    name: string;
    slug?: string;
    description?: string;
    categoryId?: string | null;
    brand?: string;
    status?: string;
}

export interface VariantRequest {
    sku: string;
    attributes: Record<string, string>;
    price: number;
    compareAtPrice?: number | null;
    weightGrams: number;
    active?: boolean;
}

export interface ProductBrowseQuery {
    q?: string;
    categorySlug?: string;
    minPrice?: number;
    maxPrice?: number;
    page?: number;
    size?: number;
    sort?: string;
}

export interface CollectionResponse {
    id: string;
    name: string;
    slug: string;
    description: string | null;
    heroImage: string | null;
    sortOrder: number;
    active: boolean;
    products: ProductSummary[];
}

export interface HomepageResponse {
    hero: CollectionResponse | null;
    collections: CollectionResponse[];
    bestSellers: ProductSummary[];
    newArrivals: ProductSummary[];
}

export interface CollectionRequest {
    name: string;
    slug?: string;
    description?: string;
    heroImage?: string;
    sortOrder: number;
    active?: boolean;
    productIds: string[];
}
