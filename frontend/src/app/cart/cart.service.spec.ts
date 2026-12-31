import { TestBed } from '@angular/core/testing';
import { CartService, MAX_LINES, MAX_QUANTITY } from './cart.service';

const open = () => {
  TestBed.resetTestingModule();
  return TestBed.inject(CartService);
};

describe('CartService', () => {
  beforeEach(() => localStorage.clear());
  afterEach(() => vi.restoreAllMocks());

  it('adds, counts, changes and removes items', () => {
    const cart = open();
    cart.add('a');
    cart.add('a');
    cart.add('b');
    expect(cart.items()).toEqual([
      { variantId: 'a', quantity: 2 },
      { variantId: 'b', quantity: 1 },
    ]);
    expect(cart.count()).toBe(3);
    cart.setQuantity('b', 5);
    cart.remove('a');
    expect(cart.items()).toEqual([{ variantId: 'b', quantity: 5 }]);
    cart.clear();
    expect(cart.count()).toBe(0);
  });

  it('remembers the cart when the page is opened again', () => {
    open().add('a');
    expect(open().items()).toEqual([{ variantId: 'a', quantity: 1 }]);
  });

  it('has limits', () => {
    const cart = open();
    for (let i = 0; i < MAX_QUANTITY; i++) {
      expect(cart.add('a')).toBe(true);
    }
    expect(cart.add('a')).toBe(false);
    for (let i = 1; i < MAX_LINES; i++) {
      expect(cart.add(`item-${i}`)).toBe(true);
    }
    expect(cart.add('one too many')).toBe(false);
    expect(cart.items()).toHaveLength(MAX_LINES);
  });

  it.each([
    'not json',
    '{}',
    'null',
    '[null, 5, {"variantId": 1, "quantity": 1}, {"variantId": "a", "quantity": 99}]',
  ])('ignores damaged storage: %s', (stored) => {
    localStorage.setItem('cart', stored);
    expect(open().items()).toEqual([]);
  });

  it('still works when the browser refuses storage', () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('denied');
    });
    const cart = open();
    cart.add('a');
    expect(cart.count()).toBe(1);
  });
});
