import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export const CATEGORIES = {
  SHIRTS: 'Shirts',
  T_SHIRTS: 'T-shirts',
  TROUSERS: 'Trousers',
  DRESSES: 'Dresses',
  ETHNIC_WEAR: 'Ethnic wear',
  JACKETS: 'Jackets',
  ACCESSORIES: 'Accessories',
} as const;
export type Category = keyof typeof CATEGORIES;

export interface Page<T> {
  items: T[];
  page: number;
  pageSize: number;
  totalItems: number;
}

export interface ProductCard {
  slug: string;
  name: string;
  category: Category;
  pricePaise: number;
  imageUrl: string | null;
  imageAlt: string | null;
  inStock: boolean;
}

export interface Product {
  slug: string;
  name: string;
  description: string;
  category: Category;
  pricePaise: number;
  images: { url: string; alt: string }[];
  variants: { id: string; size: string; colour: string; inStock: boolean }[];
}

export interface Filters {
  categories: Category[];
  sizes: string[];
  colours: string[];
}

export const FILTER_NAMES = ['q', 'category', 'size', 'colour', 'page'] as const;
export type ProductQuery = Partial<Record<(typeof FILTER_NAMES)[number], string>>;

@Injectable({ providedIn: 'root' })
export class ShopService {
  private readonly http = inject(HttpClient);

  products(query: ProductQuery): Observable<Page<ProductCard>> {
    const params = new HttpParams({ fromObject: { ...query } });
    return this.http.get<Page<ProductCard>>('/api/v1/products', { params });
  }

  product(slug: string): Observable<Product> {
    return this.http.get<Product>(`/api/v1/products/${encodeURIComponent(slug)}`);
  }

  filters(): Observable<Filters> {
    return this.http.get<Filters>('/api/v1/products/filters');
  }
}
