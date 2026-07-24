import { Routes } from '@angular/router';
import { adminGuard } from './app/core/auth/admin.guard';
import { authGuard } from './app/core/auth/auth.guard';
import { AppLayout } from './app/layout/component/app.layout';
import { AdminAudit } from './app/pages/admin/admin-audit';
import { AdminCollections } from './app/pages/admin/admin-collections';
import { AdminCoupons } from './app/pages/admin/admin-coupons';
import { AdminInventory } from './app/pages/admin/admin-inventory';
import { AdminOrders } from './app/pages/admin/admin-orders';
import { AdminReports } from './app/pages/admin/admin-reports';
import { AdminReviews } from './app/pages/admin/admin-reviews';
import { AdminProducts } from './app/pages/admin/admin-products';
import { AdminReturns } from './app/pages/admin/admin-returns';
import { Dashboard } from './app/pages/dashboard/dashboard';
import { Documentation } from './app/pages/documentation/documentation';
import { Landing } from './app/pages/landing/landing';
import { Notfound } from './app/pages/notfound/notfound';
import { Cart } from './app/pages/shop/cart';
import { Checkout } from './app/pages/shop/checkout';
import { OrderConfirmation } from './app/pages/shop/order-confirmation';
import { ProductDetail } from './app/pages/shop/product-detail';
import { Home } from './app/pages/shop/home';
import { MyOrders } from './app/pages/shop/my-orders';
import { ProductList } from './app/pages/shop/product-list';
import { TrackOrder } from './app/pages/shop/track-order';
import { Wishlist } from './app/pages/shop/wishlist';

export const appRoutes: Routes = [
    {
        path: '',
        component: AppLayout,
        canActivate: [authGuard],
        children: [
            { path: '', component: Dashboard },
            { path: 'admin/products', component: AdminProducts, canActivate: [adminGuard] },
            { path: 'admin/orders', component: AdminOrders, canActivate: [adminGuard] },
            { path: 'admin/coupons', component: AdminCoupons, canActivate: [adminGuard] },
            { path: 'admin/inventory', component: AdminInventory, canActivate: [adminGuard] },
            { path: 'admin/reviews', component: AdminReviews, canActivate: [adminGuard] },
            { path: 'admin/collections', component: AdminCollections, canActivate: [adminGuard] },
            { path: 'admin/returns', component: AdminReturns, canActivate: [adminGuard] },
            { path: 'admin/reports', component: AdminReports, canActivate: [adminGuard] },
            { path: 'admin/audit-log', component: AdminAudit, canActivate: [adminGuard] },
            { path: 'uikit', loadChildren: () => import('./app/pages/uikit/uikit.routes') },
            { path: 'documentation', component: Documentation },
            { path: 'pages', loadChildren: () => import('./app/pages/pages.routes') }
        ]
    },
    // Public storefront (no auth required)
    { path: 'shop', component: Home },
    { path: 'shop/products', component: ProductList },
    { path: 'shop/cart', component: Cart },
    { path: 'shop/checkout', component: Checkout },
    { path: 'shop/order/:orderNumber', component: OrderConfirmation },
    { path: 'shop/track', component: TrackOrder },
    { path: 'shop/orders', component: MyOrders },
    { path: 'shop/wishlist', component: Wishlist },
    { path: 'shop/:slug', component: ProductDetail },
    { path: 'landing', component: Landing },
    { path: 'notfound', component: Notfound },
    { path: 'auth', loadChildren: () => import('./app/pages/auth/auth.routes') },
    { path: '**', redirectTo: '/notfound' }
];
