import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { catchError, map, of, switchMap, tap } from 'rxjs';
import { CartService } from '../cart/cart.service';
import { RupeesPipe } from '../core/rupees.pipe';
import { SizePipe } from '../core/size.pipe';
import { CATEGORIES, Product, ShopService } from './shop.service';

interface State {
  product?: Product;
  error?: string;
}

@Component({
  selector: 'app-product-page',
  imports: [RouterLink, RupeesPipe, SizePipe],
  templateUrl: './product-page.html',
  styleUrl: './product-page.scss',
})
export class ProductPage {
  private readonly shop = inject(ShopService);
  private readonly title = inject(Title);
  private readonly cart = inject(CartService);

  protected readonly categories = CATEGORIES;
  protected readonly colour = signal('');
  protected readonly variantId = signal('');
  protected readonly message = signal<'' | 'added' | 'full' | 'choose'>('');
  protected readonly state = toSignal(
    inject(ActivatedRoute).paramMap.pipe(
      // Errors are handled per product, so the page keeps working for the next one.
      switchMap((params) =>
        this.shop.product(params.get('slug')!).pipe(
          tap((product) => {
            this.chooseColour(product, product.variants[0]?.colour ?? '');
            this.title.setTitle(`${product.name} - Clothing Store`);
          }),
          map((product): State => ({ product })),
          catchError((error: unknown) => of<State>({ error: loadError(error) })),
        ),
      ),
    ),
  );
  protected readonly colours = computed(() => [
    ...new Set(this.state()?.product?.variants.map((variant) => variant.colour)),
  ]);
  protected readonly sizes = computed(
    () => this.state()?.product?.variants.filter((v) => v.colour === this.colour()) ?? [],
  );

  protected chooseColour(product: Product, colour: string): void {
    this.colour.set(colour);
    this.message.set('');
    // With only one size to choose from, choose it.
    const [first, ...others] = product.variants.filter((v) => v.colour === colour);
    this.variantId.set(first?.inStock && others.length === 0 ? first.id : '');
  }

  protected chooseSize(variantId: string): void {
    this.variantId.set(variantId);
    this.message.set('');
  }

  protected addToCart(): void {
    if (!this.variantId()) {
      this.message.set('choose');
    } else {
      this.message.set(this.cart.add(this.variantId()) ? 'added' : 'full');
    }
  }
}

function loadError(error: unknown): string {
  return error instanceof HttpErrorResponse && error.status === 404
    ? 'This product is no longer available.'
    : "We couldn't load this product. Please try again in a few minutes.";
}
