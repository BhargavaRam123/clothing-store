import { Routes } from '@angular/router';
import { AdminProductEdit } from './admin-product-edit';
import { AdminProductList } from './admin-product-list';

export const adminRoutes: Routes = [
  { path: '', component: AdminProductList },
  // Two routes, so Angular starts a fresh page when a new product gets its ID.
  { path: 'products/new', component: AdminProductEdit },
  { path: 'products/:id', component: AdminProductEdit },
];
