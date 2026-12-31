import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { Category, Page } from '../shop/shop.service';

export type ProductStatus = 'DRAFT' | 'ACTIVE' | 'ARCHIVED';

export interface AdminProductRow {
  id: string;
  name: string;
  category: Category;
  pricePaise: number;
  status: ProductStatus;
  stock: number;
}

export interface ProductDetails {
  name: string;
  description: string;
  category: Category;
  pricePaise: number;
}

export interface AdminProduct extends ProductDetails {
  id: string;
  slug: string;
  status: ProductStatus;
  version: number;
  images: { id: string; url: string; alt: string }[];
  variants: { id: string; size: string; colour: string; stock: number }[];
}

const BASE = '/api/v1/admin/products';

@Injectable({ providedIn: 'root' })
export class AdminProductsService {
  private readonly http = inject(HttpClient);

  list(page: number): Observable<Page<AdminProductRow>> {
    return this.http.get<Page<AdminProductRow>>(BASE, {
      params: new HttpParams().set('page', page),
    });
  }

  get(id: string): Observable<AdminProduct> {
    return this.http.get<AdminProduct>(`${BASE}/${id}`);
  }

  create(details: ProductDetails): Observable<AdminProduct> {
    return this.http.post<AdminProduct>(BASE, details);
  }

  update(id: string, version: number, details: ProductDetails): Observable<AdminProduct> {
    return this.http.put<AdminProduct>(`${BASE}/${id}`, { version, details });
  }

  setStatus(id: string, status: ProductStatus): Observable<AdminProduct> {
    return this.http.put<AdminProduct>(`${BASE}/${id}/status`, { status });
  }

  addVariant(id: string, variant: { size: string; colour: string; stock: number }) {
    return this.http.post(`${BASE}/${id}/variants`, variant);
  }

  /** Sends the difference, not a new total, so a sale made meanwhile is not lost. */
  changeStock(variantId: string, change: number) {
    return this.http.post(`${BASE}/variants/${variantId}/stock`, { change });
  }

  addImage(id: string, file: File, altText: string) {
    const form = new FormData();
    form.append('file', file);
    form.append('altText', altText);
    return this.http.post(`${BASE}/${id}/images`, form);
  }

  deleteImage(id: string, imageId: string) {
    return this.http.delete(`${BASE}/${id}/images/${imageId}`);
  }
}
