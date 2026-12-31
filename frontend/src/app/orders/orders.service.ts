import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { CartItem } from '../cart/cart.service';
import { Page } from '../shop/shop.service';

export const ORDER_STATUSES = {
  AWAITING_PAYMENT: 'Awaiting payment',
  PAID: 'Paid',
  PACKED: 'Packed',
  SHIPPED: 'Shipped',
  DELIVERED: 'Delivered',
  CANCELLED: 'Cancelled',
  EXPIRED: 'Expired',
} as const;
export type OrderStatus = keyof typeof ORDER_STATUSES;

export interface QuoteLine {
  variantId: string;
  quantity: number;
  slug: string | null;
  name: string | null;
  size: string | null;
  colour: string | null;
  imageUrl: string | null;
  unitPricePaise: number;
  maxQuantity: number;
  problem: 'UNAVAILABLE' | 'SOLD_OUT' | 'NOT_ENOUGH' | null;
}

export interface Quote {
  lines: QuoteLine[];
  totalPaise: number;
  ready: boolean;
  orderingOpen: boolean;
  /** Something every customer must know before ordering, or empty. */
  notice: string;
}

export interface Address {
  recipient: string;
  phone: string;
  line1: string;
  line2: string;
  city: string;
  state: string;
  pincode: string;
}

export interface Checkout {
  idempotencyKey: string;
  items: CartItem[];
  address: Address;
  expectedTotalPaise: number;
}

export interface OrderLine {
  variantId: string;
  name: string;
  size: string;
  colour: string;
  unitPricePaise: number;
  quantity: number;
}

export interface Order {
  number: string;
  status: OrderStatus;
  totalPaise: number;
  address: Address;
  createdAt: string;
  expiresAt: string;
  lines: OrderLine[];
}

export interface AdminOrder extends Omit<Order, 'expiresAt'> {
  id: string;
  next: OrderStatus | null;
}

export interface OrderSummary {
  id: string;
  number: string;
  status: OrderStatus;
  totalPaise: number;
  items: number;
  recipient: string;
  createdAt: string;
}

@Injectable({ providedIn: 'root' })
export class OrdersService {
  private readonly http = inject(HttpClient);

  quote(items: CartItem[]): Observable<Quote> {
    return this.http.post<Quote>('/api/v1/cart/quote', { items });
  }

  place(checkout: Checkout): Observable<Order> {
    return this.http.post<Order>('/api/v1/orders', checkout);
  }

  mine(page: number): Observable<Page<OrderSummary>> {
    return this.http.get<Page<OrderSummary>>('/api/v1/orders', {
      params: new HttpParams().set('page', page),
    });
  }

  get(number: string): Observable<Order> {
    return this.http.get<Order>(`/api/v1/orders/${encodeURIComponent(number)}`);
  }

  cancel(number: string): Observable<Order> {
    return this.http.post<Order>(`/api/v1/orders/${encodeURIComponent(number)}/cancel`, null);
  }

  all(status: string, page: number): Observable<Page<OrderSummary>> {
    const params = new HttpParams({ fromObject: { page, ...(status && { status }) } });
    return this.http.get<Page<OrderSummary>>('/api/v1/admin/orders', { params });
  }

  adminGet(id: string): Observable<AdminOrder> {
    return this.http.get<AdminOrder>(`/api/v1/admin/orders/${id}`);
  }

  adminMove(id: string, status: OrderStatus): Observable<AdminOrder> {
    return this.http.put<AdminOrder>(`/api/v1/admin/orders/${id}/status`, { status });
  }
}
