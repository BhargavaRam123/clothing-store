# Phase 5: payments

**Tested with the real Razorpay in test mode on 1 January 2027:** a payment, a declined payment, an automatic refund of a cancelled order, and a signed webhook reaching the live site. The payment window was not blocked by our security policy. Automated tests and local development use a stand-in (`dev/razorpay/server.mjs`) that follows Razorpay's documentation.

**Card and UPI details never reach us.** Razorpay's own window collects them. We only learn that a payment happened.

**Three ways to hear about a payment, one place that decides.** The customer's browser tells us at once, Razorpay sends a message (a webhook), and every few minutes we ask Razorpay about orders without a payment. Any of them can be late, repeated or missing: people close the page, networks fail, servers sleep. All three end in `Settlement`, which locks the order and records each payment under its Razorpay ID, so it counts exactly once.

**Nothing is believed without proof.** Anybody can call the webhook address or pretend to have paid. Every message carries a signature made with a secret only Razorpay and we know, checked against the exact bytes received. After the browser reports a payment we still ask Razorpay what was really paid.

**Only captured money counts.** "Authorized" means the bank has reserved the money but can still release it.

**Paying too late.** An order can expire while somebody is typing a one-time password. If the items are still there, the order is revived. If not, the money goes back automatically.

**Refunds happen for** late payments whose items are gone, cancelled orders, second payments and wrong amounts. They are first written down as due and then sent, so a crash in between cannot lose one. An idempotency key makes sure Razorpay never refunds the same payment twice, even if we ask again because the answer got lost.

**Slow calls stay outside transactions.** Waiting for Razorpay while holding database locks would let one slow answer freeze the whole shop.

## Try it on your PC

`docker compose --profile app up -d --build`, place an order, and use the pretend payment window to succeed, fail or close.

## How it was switched on online

1. In Razorpay's Test Mode, create an API key and a webhook for `https://<your site>/api/v1/webhooks/razorpay` with the events `payment.captured` and `payment.failed`. Choose a long random webhook secret.
2. In Render, under **Environment**, set `STORE_PAYMENTS_RAZORPAY_KEY_ID`, `STORE_PAYMENTS_RAZORPAY_KEY_SECRET` and `STORE_PAYMENTS_RAZORPAY_WEBHOOK_SECRET`.
3. Set `STORE_SECURITY_PAYMENT_ORIGINS` to `https://checkout.razorpay.com https://api.razorpay.com https://lumberjack.razorpay.com`. Razorpay does not document this list, so watch the browser console for blocked addresses.
4. Pay with a [test method](https://razorpay.com/docs/payments/payment-gateway/web-integration/standard/integration-steps/), for example the UPI ID `success@razorpay`. Check success, failure, closing the window, and a refund.
5. Only then set `STORE_ORDERS_OPEN` to `true` in `render.yaml`. The live site shows `STORE_ORDERS_NOTICE` at checkout, so nobody mistakes it for a real shop.

Replacing the API key in Razorpay switches the old one off at once. Update both key settings in Render straight away, or customers see "Payments are not available right now".

Never use live keys before the known limits below are solved.

## Known limits
- The free server sleeps and can miss webhooks. Razorpay repeats them for 24 hours and we also ask, so payments are found, but late.
- An admin cannot refund an order by hand yet; that has to be done in Razorpay's dashboard, and our order would not show it.
- There are no tax (GST) invoices, and order emails come in phase 7.
