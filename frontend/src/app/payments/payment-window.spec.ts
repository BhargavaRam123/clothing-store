import { DOCUMENT } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { PaymentWindow } from './payment-window';
import { PaymentCheckout } from './payments.service';

const checkout: PaymentCheckout = {
  scriptUrl: 'https://pay.example/checkout.js',
  keyId: 'rzp_test_1',
  razorpayOrderId: 'order_1',
  amountPaise: 299800,
  currency: 'INR',
  secondsLeft: 600,
  name: 'Asha Rao',
  phone: '9876543210',
};

describe('PaymentWindow', () => {
  const page = window as unknown as { Razorpay?: unknown };
  let options: Record<string, unknown>;
  let scripts: HTMLScriptElement[];

  class FakeRazorpay {
    constructor(given: Record<string, unknown>) {
      options = given;
    }
    open = vi.fn();
  }

  beforeEach(() => {
    delete page.Razorpay;
    scripts = [];
    // jsdom would try to download the script, so catch it instead.
    const { head } = TestBed.inject(DOCUMENT);
    vi.spyOn(head, 'append').mockImplementation((node) => {
      scripts.push(node as HTMLScriptElement);
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
    delete page.Razorpay;
  });

  const settle = () => new Promise((resolve) => setTimeout(resolve));

  it('loads the script once and returns the payment', async () => {
    const paymentWindow = TestBed.inject(PaymentWindow);
    const first = paymentWindow.open(checkout);
    expect(scripts[0].src).toBe(checkout.scriptUrl);
    page.Razorpay = FakeRazorpay;
    scripts[0].dispatchEvent(new Event('load'));
    await settle();
    expect(options).toMatchObject({
      key: 'rzp_test_1',
      order_id: 'order_1',
      amount: 299800,
      timeout: 600,
      prefill: { name: 'Asha Rao', contact: '+919876543210' },
    });
    const pay = options['handler'] as (response: object) => void;
    pay({ razorpay_payment_id: 'pay_1', razorpay_signature: 'abc' });
    expect(await first).toEqual({ paymentId: 'pay_1', signature: 'abc' });

    const second = paymentWindow.open(checkout);
    await settle();
    (options['modal'] as { ondismiss: () => void }).ondismiss();
    expect(await second).toBeNull();
    expect(scripts).toHaveLength(1);
  });

  it.each(['error', 'load'])('fails when the script gives nothing useful (%s)', async (event) => {
    const opening = TestBed.inject(PaymentWindow).open(checkout);
    scripts[0].dispatchEvent(new Event(event));
    await expect(opening).rejects.toThrow('Payment script');
  });
});
