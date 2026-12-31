import { Component, computed, inject } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, map, of, switchMap } from 'rxjs';
import { RupeesPipe } from '../core/rupees.pipe';
import { SizePipe } from '../core/size.pipe';
import { OrdersService, Quote, QuoteLine } from '../orders/orders.service';
import { CartService } from './cart.service';

interface State {
  quote?: Quote;
  failed?: boolean;
}

@Component({
  selector: 'app-cart-page',
  imports: [RouterLink, RupeesPipe, SizePipe],
  templateUrl: './cart-page.html',
  styleUrl: './cart-page.scss',
})
export class CartPage {
  private readonly orders = inject(OrdersService);
  protected readonly cart = inject(CartService);

  protected readonly isEmpty = computed(() => this.cart.items().length === 0);
  /** Asks the server for prices and stock again after every change. */
  protected readonly state = toSignal(
    toObservable(this.cart.items).pipe(
      switchMap((items) =>
        items.length === 0
          ? of<State>({})
          : this.orders.quote(items).pipe(
              map((quote): State => ({ quote })),
              catchError(() => of<State>({ failed: true })),
            ),
      ),
    ),
    { initialValue: {} as State },
  );

  /** Every number up to what is in stock, plus the current one so the list never shows a wrong value. */
  protected choices(line: QuoteLine): number[] {
    const choices = Array.from({ length: line.maxQuantity }, (_, i) => i + 1);
    return choices.includes(line.quantity) ? choices : [...choices, line.quantity];
  }

  protected change(line: QuoteLine, value: string): void {
    this.cart.setQuantity(line.variantId, Number(value));
  }
}
