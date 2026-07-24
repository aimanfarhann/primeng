export interface CartItemResponse {
    id: string;
    variantId: string;
    productName: string | null;
    productSlug: string | null;
    sku: string | null;
    attributes: Record<string, string>;
    imageUrl: string | null;
    unitPrice: number;
    quantity: number;
    lineTotal: number;
    available: number;
}

export interface CartResponse {
    id: string;
    items: CartItemResponse[];
    subtotal: number;
    itemCount: number;
}
