import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { CartService } from '../cart/cart.service';
import { problemMessage } from '../core/problem-message';
import { RupeesPipe } from '../core/rupees.pipe';
import { SizePipe } from '../core/size.pipe';
import { OrdersService, Quote } from './orders.service';
import { STATES } from './states';

@Component({
  selector: 'app-checkout',
  imports: [ReactiveFormsModule, RouterLink, RupeesPipe, SizePipe],
  templateUrl: './checkout.html',
  styleUrl: './checkout.scss',
})
export class Checkout {
  private readonly orders = inject(OrdersService);
  private readonly cart = inject(CartService);
  private readonly router = inject(Router);

  /** One key for this visit to the page: sending the form again can never create a second order. */
  private readonly idempotencyKey = crypto.randomUUID();
  private readonly items = this.cart.items();

  protected readonly states = STATES;
  protected readonly quote = signal<Quote | null>(null);
  protected readonly error = signal('');
  protected readonly busy = signal(false);

  // Keep these rules in step with Address.java.
  protected readonly form = inject(NonNullableFormBuilder).group({
    recipient: ['', [Validators.required, Validators.maxLength(100)]],
    phone: ['', [Validators.required, Validators.pattern(/^[6-9]\d{9}$/)]],
    line1: ['', [Validators.required, Validators.maxLength(200)]],
    line2: ['', Validators.maxLength(200)],
    city: ['', [Validators.required, Validators.maxLength(100)]],
    state: ['', Validators.required],
    pincode: ['', [Validators.required, Validators.pattern(/^[1-9]\d{5}$/)]],
  });

  constructor() {
    this.orders.quote(this.items).subscribe({
      next: (quote) => {
        // The cart page explains problems, so anything unusual goes back there.
        if (quote.ready && quote.orderingOpen) {
          this.quote.set(quote);
        } else {
          void this.router.navigateByUrl('/cart');
        }
      },
      error: (error: unknown) => this.error.set(problemMessage(error)),
    });
  }

  protected invalid(name: keyof typeof this.form.controls): boolean {
    const control = this.form.controls[name];
    return control.touched && control.invalid;
  }

  protected submit(quote: Quote): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.orders
      .place({
        idempotencyKey: this.idempotencyKey,
        items: this.items,
        address: this.form.getRawValue(),
        expectedTotalPaise: quote.totalPaise,
      })
      .subscribe({
        next: ({ number }) => {
          this.cart.clear();
          void this.router.navigate(['/orders', number]);
        },
        error: (error: unknown) => {
          this.error.set(problemMessage(error));
          this.busy.set(false);
        },
      });
  }
}
