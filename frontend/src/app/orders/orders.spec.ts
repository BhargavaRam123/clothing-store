import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AdminOrderPage } from '../admin/admin-order';
import { CartPage } from '../cart/cart-page';
import { PaymentWindow } from '../payments/payment-window';
import { Checkout } from './checkout';
import { OrderList } from './order-list';
import { OrderPage } from './order-page';
import { Order, OrderSummary, Quote, QuoteLine } from './orders.service';

@Component({ template: 'elsewhere' })
class Elsewhere {}

const line: QuoteLine = {
  variantId: 'v1',
  quantity: 2,
  slug: 'linen-shirt-1',
  name: 'Linen Shirt',
  size: 'M',
  colour: 'Blue',
  imageUrl: '/api/v1/images/1',
  unitPricePaise: 149900,
  maxQuantity: 3,
  problem: null,
};
const quote: Quote = {
  lines: [line],
  totalPaise: 299800,
  ready: true,
  orderingOpen: true,
  notice: '',
};
const order: Order = {
  number: 'CS-7K3M9QXB',
  status: 'AWAITING_PAYMENT',
  totalPaise: 299800,
  address: {
    recipient: 'Asha Rao',
    phone: '9876543210',
    line1: '12 MG Road',
    line2: 'Near the park',
    city: 'Bengaluru',
    state: 'Karnataka',
    pincode: '560001',
  },
  createdAt: '2026-12-31T10:00:00Z',
  expiresAt: '2026-12-31T10:15:00Z',
  lines: [
    {
      variantId: 'v1',
      name: 'Linen Shirt',
      size: 'FREE',
      colour: 'Blue',
      unitPricePaise: 149900,
      quantity: 2,
    },
  ],
};

let http: HttpTestingController;
let harness: RouterTestingHarness;

async function open(url: string): Promise<void> {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([
        { path: 'cart', component: CartPage },
        { path: 'checkout', component: Checkout },
        { path: 'orders', component: OrderList },
        { path: 'orders/:number', component: OrderPage },
        { path: 'admin/orders', component: OrderList, data: { admin: true } },
        { path: 'admin/orders/:id', component: AdminOrderPage },
        { path: '**', component: Elsewhere },
      ]),
    ],
  });
  http = TestBed.inject(HttpTestingController);
  harness = await RouterTestingHarness.create(url);
}

async function answer(method: string, url: string, body: object): Promise<unknown> {
  const request = http.expectOne({ method, url });
  request.flush(body);
  await harness.fixture.whenStable();
  return request.request.body;
}

async function refuse(url: string, status: number, detail?: string): Promise<void> {
  http.expectOne(url).flush({ detail }, { status, statusText: 'x' });
  await harness.fixture.whenStable();
}

const page = () => harness.routeNativeElement!.parentElement!;
const text = () => page().textContent.replace(/\s+/g, ' ');
const url = () => TestBed.inject(Router).url;

async function click(label: string): Promise<void> {
  [...page().querySelectorAll('button')].find((b) => b.textContent.trim() === label)!.click();
  await harness.fixture.whenStable();
}

const fillCart = (...items: object[]) => localStorage.setItem('cart', JSON.stringify(items));
const inCart = { variantId: 'v1', quantity: 2 };

beforeEach(() => localStorage.clear());
afterEach(() => vi.restoreAllMocks());

describe('CartPage', () => {
  const QUOTE = '/api/v1/cart/quote';

  it('says when the cart is empty', async () => {
    await open('/cart');
    expect(text()).toContain('Your cart is empty.');
    http.expectNone(QUOTE);
  });

  it('shows prices from the server and asks again after a change', async () => {
    fillCart(inCart);
    await open('/cart');
    expect(await answer('POST', QUOTE, quote)).toEqual({ items: [inCart] });
    expect(text()).toContain('Linen Shirt');
    expect(text()).toContain('₹2,998');
    expect(page().querySelector('[href="/checkout"]')).not.toBeNull();

    const select = page().querySelector('select')!;
    expect([...select.options].map((option) => option.text.trim())).toEqual(['1', '2', '3']);
    expect(select.value).toBe('2');
    select.value = '3';
    select.dispatchEvent(new Event('change'));
    await harness.fixture.whenStable();
    expect(await answer('POST', QUOTE, quote)).toEqual({
      items: [{ variantId: 'v1', quantity: 3 }],
    });

    await click('Remove');
    expect(text()).toContain('Your cart is empty.');
  });

  it('explains problems and does not allow checkout', async () => {
    fillCart(inCart);
    await open('/cart');
    const gone = { ...line, variantId: 'v2', name: null, maxQuantity: 0 };
    await answer('POST', QUOTE, {
      ...quote,
      ready: false,
      lines: [
        { ...line, maxQuantity: 1, problem: 'NOT_ENOUGH' },
        { ...line, variantId: 'v3', maxQuantity: 0, problem: 'SOLD_OUT' },
        { ...gone, problem: 'UNAVAILABLE' },
      ],
    });
    expect(text()).toContain('Only 1 left');
    expect(text()).toContain('Sold out');
    expect(text()).toContain('No longer available');
    expect(page().querySelector('select')!.value).toBe('2');
    expect(page().querySelector('[href="/checkout"]')).toBeNull();
  });

  it('keeps the cart when ordering is closed or the shop cannot be reached', async () => {
    fillCart(inCart);
    await open('/cart');
    await answer('POST', QUOTE, { ...quote, orderingOpen: false });
    expect(text()).toContain("Ordering isn't open yet");
    expect(page().querySelector('[href="/checkout"]')).toBeNull();

    const select = page().querySelector('select')!;
    select.value = '1';
    select.dispatchEvent(new Event('change'));
    await harness.fixture.whenStable();
    await refuse(QUOTE, 500);
    expect(text()).toContain('Your items are safe');
  });
});

describe('Checkout', () => {
  const fill = (values: Record<string, string>) => {
    for (const [id, value] of Object.entries(values)) {
      const input = page().querySelector<HTMLInputElement>(`#${id}`)!;
      input.value = value;
      input.dispatchEvent(new Event(id === 'state' ? 'change' : 'input'));
    }
  };
  const submit = async () => {
    page().querySelector('form')!.dispatchEvent(new Event('submit'));
    await harness.fixture.whenStable();
  };

  async function openCheckout(): Promise<void> {
    fillCart(inCart);
    await open('/checkout');
    await answer('POST', '/api/v1/cart/quote', quote);
  }

  it('places the order, empties the cart and opens the order', async () => {
    await openCheckout();
    fill({ ...order.address });
    await submit();
    expect(await answer('POST', '/api/v1/orders', order)).toEqual({
      idempotencyKey: expect.stringMatching(/^[0-9a-f-]{36}$/),
      items: [inCart],
      address: order.address,
      expectedTotalPaise: 299800,
    });
    expect(url()).toBe('/orders/CS-7K3M9QXB');
    expect(localStorage.getItem('cart')).toBe('[]');
  });

  it('shows a notice only when there is one', async () => {
    await openCheckout();
    expect(page().querySelector('[role=note]')).toBeNull();
    TestBed.resetTestingModule();
    fillCart(inCart);
    await open('/checkout');
    await answer('POST', '/api/v1/cart/quote', { ...quote, notice: 'This is a test shop.' });
    expect(page().querySelector('[role=note]')?.textContent).toBe('This is a test shop.');
  });

  it('uses the same key when the form is sent again, and keeps the cart', async () => {
    await openCheckout();
    fill({ ...order.address });
    await submit();
    await submit(); // Ignored while the first is on its way.
    const first = http.expectOne('/api/v1/orders');
    first.flush({ detail: 'A price has changed.' }, { status: 409, statusText: 'x' });
    await harness.fixture.whenStable();
    expect(page().querySelector('[role=alert]')?.textContent).toBe('A price has changed.');
    expect(JSON.parse(localStorage.getItem('cart')!)).toEqual([inCart]);

    await submit();
    const second = http.expectOne('/api/v1/orders').request.body as { idempotencyKey: string };
    expect(second.idempotencyKey).toBe(
      (first.request.body as { idempotencyKey: string }).idempotencyKey,
    );
  });

  it('checks the address before sending it', async () => {
    await openCheckout();
    fill({ phone: '+919876543210', pincode: '012345', line2: 'x'.repeat(201) });
    await submit();
    http.expectNone('/api/v1/orders');
    for (const message of ['name of the person', 'without +91', 'house number', 'at most 200']) {
      expect(text()).toContain(message);
    }
    for (const message of ['city or town', 'Choose a state.', '6-digit PIN code']) {
      expect(text()).toContain(message);
    }
  });

  it.each([{ ready: false }, { orderingOpen: false }])(
    'goes back to the cart when it cannot be ordered: %o',
    async (change) => {
      fillCart(inCart);
      await open('/checkout');
      await answer('POST', '/api/v1/cart/quote', { ...quote, ...change });
      expect(url()).toBe('/cart');
    },
  );

  it('explains when the shop cannot be reached', async () => {
    fillCart(inCart);
    await open('/checkout');
    await refuse('/api/v1/cart/quote', 500);
    expect(text()).toContain('Something went wrong');
  });
});

describe('OrderPage', () => {
  const ORDER = '/api/v1/orders/CS-7K3M9QXB';
  const PAYMENT = `${ORDER}/payment`;
  const checkout = { scriptUrl: 'https://pay.example/checkout.js' };
  const paymentWindow = { open: vi.fn() };

  async function answerPage(status: string, state: string): Promise<void> {
    http.expectOne({ method: 'GET', url: ORDER }).flush({ ...order, status });
    http.expectOne({ method: 'GET', url: PAYMENT }).flush({ state });
    await settle();
  }

  /** Lets the page's promises finish. */
  async function settle(): Promise<void> {
    await vi.advanceTimersByTimeAsync(1);
    harness.fixture.detectChanges();
  }

  async function flush(method: string, address: string, body: object): Promise<unknown> {
    const request = http.expectOne({ method, url: address });
    request.flush(body);
    await settle();
    return request.request.body;
  }

  async function press(label: string): Promise<void> {
    [...page().querySelectorAll('button')].find((b) => b.textContent.trim() === label)!.click();
    await settle();
  }

  beforeEach(async () => {
    TestBed.overrideProvider(PaymentWindow, { useValue: paymentWindow });
    paymentWindow.open.mockReset();
    await open('/orders/CS-7K3M9QXB');
    vi.useFakeTimers();
  });

  afterEach(() => vi.useRealTimers());

  it('shows the order and cancels it only after asking', async () => {
    const ask = vi.spyOn(window, 'confirm').mockReturnValue(false);
    await answerPage('AWAITING_PAYMENT', 'UNPAID');
    expect(text()).toContain('Awaiting payment');
    expect(text()).toContain('Linen Shirt, Blue, One size');
    expect(text()).toContain('Near the park');
    await press('Cancel order');
    http.expectNone(`${ORDER}/cancel`);

    ask.mockReturnValue(true);
    await press('Cancel order');
    await flush('POST', `${ORDER}/cancel`, { ...order, status: 'CANCELLED' });
    expect(text()).toContain('Cancelled');
    expect(text()).not.toContain('Cancel order');
  });

  it('pays, waits for the bank and shows the order as paid', async () => {
    paymentWindow.open.mockResolvedValue({ paymentId: 'pay_1', signature: 'abc' });
    await answerPage('AWAITING_PAYMENT', 'UNPAID');
    await press('Pay ₹2,998');
    await flush('POST', PAYMENT, checkout);
    expect(paymentWindow.open).toHaveBeenCalledWith(checkout);
    expect(await flush('POST', `${PAYMENT}/confirm`, { state: 'UNPAID' })).toEqual({
      paymentId: 'pay_1',
      signature: 'abc',
    });
    await flush('GET', PAYMENT, { state: 'UNPAID' });
    expect(text()).toContain('Checking your payment');
    await vi.advanceTimersByTimeAsync(2000);
    await flush('GET', PAYMENT, { state: 'PAID' });
    await answerPage('PAID', 'PAID');
    expect(text()).toContain('Paid');
    expect(text()).not.toContain('Checking your payment');
    expect(text()).not.toContain('Pay ₹');
  });

  it('asks people not to pay twice when the bank is slow', async () => {
    paymentWindow.open.mockResolvedValue({ paymentId: 'pay_1', signature: 'abc' });
    await answerPage('AWAITING_PAYMENT', 'UNPAID');
    await press('Pay ₹2,998');
    await flush('POST', PAYMENT, checkout);
    await flush('POST', `${PAYMENT}/confirm`, { state: 'UNPAID' });
    for (let i = 0; i < 15; i++) {
      await flush('GET', PAYMENT, { state: 'UNPAID' });
      await vi.advanceTimersByTimeAsync(2000);
    }
    await answerPage('AWAITING_PAYMENT', 'UNPAID');
    expect(text()).toContain("Please don't pay again");
  });

  it('allows another try after the window was closed', async () => {
    paymentWindow.open.mockResolvedValue(null);
    await answerPage('AWAITING_PAYMENT', 'UNPAID');
    await press('Pay ₹2,998');
    await flush('POST', PAYMENT, checkout);
    await answerPage('AWAITING_PAYMENT', 'UNPAID');
    expect(text()).toContain('You have not paid yet');
    const button = [...page().querySelectorAll('button')].find((b) => /Pay/.test(b.textContent));
    expect(button?.disabled).toBe(false);
  });

  it('explains when payment cannot start', async () => {
    await answerPage('AWAITING_PAYMENT', 'UNPAID');
    await press('Pay ₹2,998');
    http
      .expectOne(PAYMENT)
      .flush({ detail: 'This order can no longer be paid.' }, { status: 409, statusText: 'x' });
    await settle();
    expect(text()).toContain('can no longer be paid');
  });

  it.each([
    ['AWAITING_PAYMENT', 'CLOSED', 'payment is coming soon'],
    ['EXPIRED', 'UNPAID', 'not paid in time'],
    ['EXPIRED', 'REFUNDING', 'on its way back'],
    ['CANCELLED', 'REFUNDED', 'Your payment was refunded'],
  ])('explains an order that is %s with payment %s', async (status, state, message) => {
    await answerPage(status, state);
    expect(text()).toContain(message);
    expect(text()).not.toContain('Pay ₹');
  });

  it('explains when an order is not found', async () => {
    http.expectOne(ORDER).flush({ detail: 'Order not found.' }, { status: 404, statusText: 'x' });
    await settle();
    expect(text()).toContain('Order not found.');
  });
});

describe('OrderList', () => {
  const summary: OrderSummary = {
    id: 'o1',
    number: 'CS-7K3M9QXB',
    status: 'PAID',
    totalPaise: 299800,
    items: 2,
    recipient: 'Asha Rao',
    createdAt: '2026-12-31T10:00:00Z',
  };
  const result = { items: [summary], page: 1, pageSize: 1, totalItems: 3 };

  it("lists a customer's own orders", async () => {
    await open('/orders?page=1');
    await answer('GET', '/api/v1/orders?page=1', result);
    expect(page().querySelector('td a')?.getAttribute('href')).toBe('/orders/CS-7K3M9QXB');
    expect(text()).not.toContain('Asha Rao');
    expect(text()).toContain('Newer');
    expect(text()).toContain('Older');
  });

  it('lets admins filter every order', async () => {
    await open('/admin/orders');
    await answer('GET', '/api/v1/admin/orders?page=0', result);
    expect(page().querySelector('td a')?.getAttribute('href')).toBe('/admin/orders/o1');
    expect(text()).toContain('Asha Rao');

    const select = page().querySelector('select')!;
    for (const [value, address] of [
      ['PAID', '/admin/orders?status=PAID'],
      ['', '/admin/orders'],
    ]) {
      select.value = value;
      select.dispatchEvent(new Event('change'));
      await harness.fixture.whenStable();
      const query = value ? `page=0&status=${value}` : 'page=0';
      await answer('GET', `/api/v1/admin/orders?${query}`, { ...result, items: [], page: 0 });
      expect(url()).toBe(address);
      expect(text()).toContain('No orders here yet.');
    }
  });

  it('explains a failure', async () => {
    await open('/orders');
    await refuse('/api/v1/orders?page=0', 500);
    expect(text()).toContain('Something went wrong');
  });
});

describe('AdminOrderPage', () => {
  it('moves an order to its next step and then stops', async () => {
    await open('/admin/orders/o1');
    await answer('GET', '/api/v1/admin/orders/o1', {
      ...order,
      id: 'o1',
      status: 'SHIPPED',
      next: 'DELIVERED',
    });
    await click('Mark as delivered');
    const sent = await answer('PUT', '/api/v1/admin/orders/o1/status', {
      ...order,
      status: 'DELIVERED',
      next: null,
    });
    expect(sent).toEqual({ status: 'DELIVERED' });
    expect(text()).toContain('Delivered');
    expect(text()).not.toContain('Mark as');
  });

  it('shows why a change was refused', async () => {
    await open('/admin/orders/o1');
    await refuse('/api/v1/admin/orders/o1', 404, 'Order not found.');
    expect(page().querySelector('[role=alert]')?.textContent).toBe('Order not found.');
  });
});
