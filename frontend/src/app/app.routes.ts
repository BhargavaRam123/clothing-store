import { Routes } from '@angular/router';
import { adminGuard } from './auth/admin.guard';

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
