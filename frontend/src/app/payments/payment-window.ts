import { DOCUMENT, inject, Injectable } from '@angular/core';
import { PaymentCheckout, PaymentResult } from './payments.service';

/** What Razorpay's own script expects. Card and UPI details go straight to them, never through us. */
interface RazorpayOptions {
  key: string;
  order_id: string;
  amount: number;
  currency: string;
  name: string;
  timeout: number;
  prefill: { name: string; contact: string };
  handler: (response: { razorpay_payment_id: string; razorpay_signature: string }) => void;
  modal: { ondismiss: () => void };
}

type RazorpayConstructor = new (options: RazorpayOptions) => { open(): void };

@Injectable({ providedIn: 'root' })
export class PaymentWindow {
  private readonly document = inject(DOCUMENT);

  /** Resolves to null when the customer closes the window without paying. */
  async open(checkout: PaymentCheckout): Promise<PaymentResult | null> {
    const Razorpay = await this.load(checkout.scriptUrl);
    return new Promise((resolve) => {
      new Razorpay({
        key: checkout.keyId,
        order_id: checkout.razorpayOrderId,
        amount: checkout.amountPaise,
        currency: checkout.currency,
        name: 'Clothing Store',
        timeout: checkout.secondsLeft,
        prefill: { name: checkout.name, contact: `+91${checkout.phone}` },
        handler: (response) =>
          resolve({
            paymentId: response.razorpay_payment_id,
            signature: response.razorpay_signature,
          }),
        modal: { ondismiss: () => resolve(null) },
      }).open();
    });
  }

  /** Loaded only when somebody pays, so other pages stay fast and private. */
  private load(scriptUrl: string): Promise<RazorpayConstructor> {
    const page = this.document.defaultView as unknown as { Razorpay?: RazorpayConstructor };
    if (page.Razorpay) {
      return Promise.resolve(page.Razorpay);
    }
    return new Promise((resolve, reject) => {
      const script = this.document.createElement('script');
      script.src = scriptUrl;
      script.onload = () =>
        page.Razorpay ? resolve(page.Razorpay) : reject(new Error('Payment script is empty'));
      script.onerror = () => {
        script.remove(); // So that trying again loads it again.
        reject(new Error('Payment script did not load'));
      };
      this.document.head.append(script);
    });
  }
}
