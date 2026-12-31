import { DatePipe } from '@angular/common';
import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { catchError, map, of, switchMap } from 'rxjs';
import { problemMessage } from '../core/problem-message';
import { RupeesPipe } from '../core/rupees.pipe';
import { Page } from '../shop/shop.service';
import { ORDER_STATUSES, OrdersService, OrderStatus, OrderSummary } from './orders.service';

interface State {
  result?: Page<OrderSummary>;
  error?: string;
}

/** A customer's own orders, or every order when the route says `admin: true`. */
@Component({
  selector: 'app-order-list',
  imports: [DatePipe, RouterLink, RupeesPipe],
  templateUrl: './order-list.html',
})
export class OrderList {
  private readonly orders = inject(OrdersService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  protected readonly admin = this.route.snapshot.data['admin'] === true;
  protected readonly statuses = ORDER_STATUSES;
  protected readonly statusNames = Object.keys(ORDER_STATUSES) as OrderStatus[];
  private readonly params = toSignal(this.route.queryParamMap, { requireSync: true });
  protected readonly status = computed(() => this.params().get('status') ?? '');
  protected readonly state = toSignal(
    this.route.queryParamMap.pipe(
      switchMap((params) => {
        const page = Number(params.get('page') ?? 0);
        const request = this.admin
          ? this.orders.all(params.get('status') ?? '', page)
          : this.orders.mine(page);
        return request.pipe(
          map((result): State => ({ result })),
          catchError((error: unknown) => of<State>({ error: problemMessage(error) })),
        );
      }),
    ),
  );

  protected link(order: OrderSummary): string[] {
    return this.admin ? ['/admin/orders', order.id] : ['/orders', order.number];
  }

  protected filter(status: string): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: status ? { status } : {},
    });
  }
}
