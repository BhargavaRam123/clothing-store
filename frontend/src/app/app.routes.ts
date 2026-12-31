import { Routes } from '@angular/router';
import { adminGuard } from './auth/admin.guard';
import { signedInGuard } from './auth/signed-in.guard';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    title: 'Clothing Store',
    loadComponent: () => import('./shop/product-list').then((m) => m.ProductList),
  },
  {
    path: 'products/:slug',
    title: 'Product - Clothing Store',
    loadComponent: () => import('./shop/product-page').then((m) => m.ProductPage),
  },
  {
    path: 'cart',
    title: 'Cart - Clothing Store',
    loadComponent: () => import('./cart/cart-page').then((m) => m.CartPage),
  },
  {
    path: 'checkout',
    title: 'Check out - Clothing Store',
    canActivate: [signedInGuard],
    loadComponent: () => import('./orders/checkout').then((m) => m.Checkout),
  },
  {
    path: 'orders',
    title: 'Your orders - Clothing Store',
    canActivate: [signedInGuard],
    loadComponent: () => import('./orders/order-list').then((m) => m.OrderList),
  },
  {
    path: 'orders/:number',
    title: 'Your order - Clothing Store',
    canActivate: [signedInGuard],
    loadComponent: () => import('./orders/order-page').then((m) => m.OrderPage),
  },
  {
    path: 'login',
    title: 'Log in - Clothing Store',
    loadComponent: () => import('./auth/login').then((m) => m.Login),
  },
  {
    path: 'register',
    title: 'Create account - Clothing Store',
    loadComponent: () => import('./auth/register').then((m) => m.Register),
  },
  {
    path: 'admin',
    title: 'Admin - Clothing Store',
    canActivate: [adminGuard],
    loadChildren: () => import('./admin/admin.routes').then((m) => m.adminRoutes),
  },
  { path: '**', redirectTo: '' },
];
