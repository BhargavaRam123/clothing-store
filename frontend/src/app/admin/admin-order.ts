import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { problemMessage } from '../core/problem-message';
import { OrderLines } from '../orders/order-lines';
import { AdminOrder, ORDER_STATUSES, OrdersService, OrderStatus } from '../orders/orders.service';

@Component({
  selector: 'app-admin-order',
  imports: [DatePipe, OrderLines, RouterLink],
  template: `
    <p><a routerLink="/admin/orders">All orders</a></p>
    <p class="error" role="alert">{{ error() }}</p>
    @if (order(); as order) {
      <h1>Order {{ order.number }}</h1>
      <p role="status">
        <strong>{{ statuses[order.status] }}</strong>, placed
        {{ order.createdAt | date: 'd MMM y, h:mm a' }}
      </p>
      @if (order.next; as next) {
        <p>
          <button
            type="button"
            class="button-primary"
            [disabled]="busy()"
            (click)="move(order, next)"
          >
            Mark as {{ statuses[next].toLowerCase() }}
          </button>
        </p>
      }
      <app-order-lines [order]="order" />
    }
  `,
})
export class AdminOrderPage {
  private readonly orders = inject(OrdersService);

  protected readonly statuses = ORDER_STATUSES;
  protected readonly order = signal<AdminOrder | null>(null);
  protected readonly error = signal('');
  protected readonly busy = signal(false);

  constructor() {
    this.run(this.orders.adminGet(inject(ActivatedRoute).snapshot.paramMap.get('id')!));
  }

  protected move(order: AdminOrder, status: OrderStatus): void {
    this.run(this.orders.adminMove(order.id, status));
  }

  private run(request: Observable<AdminOrder>): void {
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
