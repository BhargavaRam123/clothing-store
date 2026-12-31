import { computed, Injectable, signal } from '@angular/core';

export interface CartItem {
  variantId: string;
  quantity: number;
}

// Keep these limits in step with CartItem.java.
export const MAX_QUANTITY = 10;
export const MAX_LINES = 20;
const STORAGE_KEY = 'cart';

/**
 * The cart lives in this browser, so it works without an account. It only remembers what and how many:
 * names, prices and stock always come fresh from the server.
 */
@Injectable({ providedIn: 'root' })
export class CartService {
  private readonly current = signal<CartItem[]>(load());

  readonly items = this.current.asReadonly();
  readonly count = computed(() => this.current().reduce((sum, item) => sum + item.quantity, 0));

  /** Returns false when the cart is full, or already has the most we sell of this item. */
  add(variantId: string): boolean {
    const existing = this.current().find((item) => item.variantId === variantId);
    if (existing) {
      if (existing.quantity >= MAX_QUANTITY) {
        return false;
      }
      this.setQuantity(variantId, existing.quantity + 1);
      return true;
    }
    if (this.current().length >= MAX_LINES) {
      return false;
    }
    this.save([...this.current(), { variantId, quantity: 1 }]);
    return true;
  }

  setQuantity(variantId: string, quantity: number): void {
    this.save(
      this.current().map((item) => (item.variantId === variantId ? { variantId, quantity } : item)),
    );
  }

  remove(variantId: string): void {
    this.save(this.current().filter((item) => item.variantId !== variantId));
  }

  clear(): void {
    this.save([]);
  }

  private save(items: CartItem[]): void {
    this.current.set(items);
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(items));
    } catch {
      // Private windows may refuse storage. The cart then lasts until the page is closed.
    }
  }
}

/** Anything in storage may be damaged or edited, so only well-formed items are kept. */
function load(): CartItem[] {
  try {
    const stored: unknown = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '[]');
    return Array.isArray(stored) ? stored.filter(isCartItem).slice(0, MAX_LINES) : [];
  } catch {
    return [];
  }
}

function isCartItem(value: unknown): value is CartItem {
  const item = value as CartItem | null;
  return (
    typeof item?.variantId === 'string' &&
    Number.isInteger(item.quantity) &&
    item.quantity >= 1 &&
    item.quantity <= MAX_QUANTITY
  );
}
