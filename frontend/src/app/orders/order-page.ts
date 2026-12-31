import { DatePipe } from '@angular/common';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { problemMessage } from '../core/problem-message';
import { RupeesPipe } from '../core/rupees.pipe';
import { PaymentWindow } from '../payments/payment-window';
import { PaymentsService, PaymentState } from '../payments/payments.service';
import { OrderLines } from './order-lines';
import { Order, ORDER_STATUSES, OrdersService } from './orders.service';

const CHECK_EVERY_MS = 2000;
const CHECKS = 15;

@Component({
  selector: 'app-order-page',
  imports: [DatePipe, OrderLines, RouterLink, RupeesPipe],
  templateUrl: './order-page.html',
  styleUrl: './order-page.scss',
})
export class OrderPage {
  private readonly orders = inject(OrdersService);
  private readonly payments = inject(PaymentsService);
  private readonly paymentWindow = inject(PaymentWindow);
  private readonly number = inject(ActivatedRoute).snapshot.paramMap.get('number')!;
  private closed = false;

  protected readonly statuses = ORDER_STATUSES;
  protected readonly order = signal<Order | null>(null);
  protected readonly payment = signal<PaymentState | null>(null);
  protected readonly message = signal('');
  protected readonly error = signal('');
  protected readonly busy = signal(false);

  constructor() {
    inject(DestroyRef).onDestroy(() => (this.closed = true));
    void this.run(() => this.load());
  }

  protected cancel(): void {
    if (confirm('Cancel this order?')) {
      void this.run(async () =>
        this.order.set(await firstValueFrom(this.orders.cancel(this.number))),
      );
    }
  }

  protected pay(): void {
    void this.run(async () => {
      const checkout = await firstValueFrom(this.payments.start(this.number));
      const result = await this.paymentWindow.open(checkout);
      if (result) {
        this.message.set('Checking your payment…');
        await firstValueFrom(this.payments.confirm(this.number, result));
        await this.waitForPayment();
      } else {
        this.message.set('You have not paid yet. You can try again until the time runs out.');
      }
      await this.load();
    });
  }

  private async load(): Promise<void> {
    const [order, payment] = await Promise.all([
      firstValueFrom(this.orders.get(this.number)),
      firstValueFrom(this.payments.state(this.number)),
    ]);
    this.order.set(order);
    this.payment.set(payment);
  }

  /** Banks sometimes take a few seconds. Our server also keeps checking after this page is closed. */
  private async waitForPayment(): Promise<void> {
    for (let i = 0; i < CHECKS && !this.closed; i++) {
      if ((await firstValueFrom(this.payments.state(this.number))) !== 'UNPAID') {
        this.message.set('');
        return;
      }
      await new Promise((resolve) => setTimeout(resolve, CHECK_EVERY_MS));
    }
    this.message.set(
      "Your bank hasn't confirmed the payment yet. Please don't pay again. This page will show it as paid once it arrives.",
    );
  }

  private async run(action: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    this.message.set('');
    try {
      await action();
    } catch (error: unknown) {
      this.error.set(problemMessage(error));
    } finally {
      this.busy.set(false);
    }
  }
}
