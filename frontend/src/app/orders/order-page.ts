import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { problemMessage } from '../core/problem-message';
import { OrderLines } from './order-lines';
import { Order, ORDER_STATUSES, OrdersService } from './orders.service';

@Component({
  selector: 'app-order-page',
  imports: [DatePipe, OrderLines, RouterLink],
  template: `
    <p><a routerLink="/orders">Your orders</a></p>
    @if (order(); as order) {
      <h1>Order {{ order.number }}</h1>
      <p role="status">
        <strong>{{ statuses[order.status] }}</strong>, placed
        {{ order.createdAt | date: 'd MMM y, h:mm a' }}
      </p>
      @if (order.status === 'AWAITING_PAYMENT') {
        <p>
          We're holding these items for you until {{ order.expiresAt | date: 'h:mm a' }}. Online
          payment is coming soon.
        </p>
        <p>
          <button type="button" [disabled]="busy()" (click)="cancel(order)">Cancel order</button>
        </p>
      } @else if (order.status === 'EXPIRED') {
        <p>This order was not paid in time, so its items went back on sale.</p>
      }
      <p class="error" role="alert">{{ error() }}</p>
      <app-order-lines [order]="order" />
    } @else if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    } @else {
      <p>Loading…</p>
    }
  `,
})
export class OrderPage {
  private readonly orders = inject(OrdersService);

  protected readonly statuses = ORDER_STATUSES;
  protected readonly order = signal<Order | null>(null);
  protected readonly error = signal('');
  protected readonly busy = signal(false);

  constructor() {
    this.run(this.orders.get(inject(ActivatedRoute).snapshot.paramMap.get('number')!));
  }

  protected cancel(order: Order): void {
    if (confirm('Cancel this order?')) {
      this.run(this.orders.cancel(order.number));
    }
  }

  private run(request: Observable<Order>): void {
    this.busy.set(true);
    this.error.set('');
    request.subscribe({
      next: (order) => {
        this.order.set(order);
        this.busy.set(false);
      },
      error: (error: unknown) => {
        this.error.set(problemMessage(error));
        this.busy.set(false);
      },
    });
  }
}
