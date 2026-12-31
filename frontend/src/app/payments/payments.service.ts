import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';

export type PaymentState = 'CLOSED' | 'UNPAID' | 'PAID' | 'REFUNDING' | 'REFUNDED';

export interface PaymentCheckout {
  scriptUrl: string;
  keyId: string;
  razorpayOrderId: string;
  amountPaise: number;
  currency: string;
  secondsLeft: number;
  name: string;
  phone: string;
}

export interface PaymentResult {
  paymentId: string;
  signature: string;
}

@Injectable({ providedIn: 'root' })
export class PaymentsService {
  private readonly http = inject(HttpClient);

  state(number: string): Observable<PaymentState> {
    return this.http.get<{ state: PaymentState }>(url(number)).pipe(map(({ state }) => state));
  }

  start(number: string): Observable<PaymentCheckout> {
    return this.http.post<PaymentCheckout>(url(number), null);
  }

  confirm(number: string, result: PaymentResult): Observable<PaymentState> {
    return this.http
      .post<{ state: PaymentState }>(`${url(number)}/confirm`, result)
      .pipe(map(({ state }) => state));
  }
}

const url = (number: string) => `/api/v1/orders/${encodeURIComponent(number)}/payment`;
