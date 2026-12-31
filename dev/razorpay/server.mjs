// A stand-in for Razorpay, for tests and local development only. No real money, no real Razorpay.
// It follows the documented API closely enough to exercise our code, and can misbehave on request.
import { createHmac, randomBytes, randomUUID } from 'node:crypto';
import { createServer } from 'node:http';

const { KEY_ID, KEY_SECRET, WEBHOOK_SECRET, WEBHOOK_URL = '', PORT = '9091' } = process.env;
const orders = new Map();
const payments = new Map();
const refundsByKey = new Map();
let failuresLeft = 0;

const id = (prefix) => `${prefix}_${randomBytes(7).toString('hex')}`;
const now = () => Math.floor(Date.now() / 1000);
const hmac = (secret, message) => createHmac('sha256', secret).update(message).digest('hex');

class Refused extends Error {
  constructor(status, description) {
    super(description);
    this.status = status;
  }
}

function createOrder({ amount, currency, receipt }) {
  if (!Number.isInteger(amount)) throw new Refused(400, 'The amount must be an integer.');
  if (amount < 100) throw new Refused(400, 'The amount must be at least INR 1.00');
  if (currency !== 'INR') throw new Refused(400, 'Currency is not supported');
  if (receipt?.length > 40) throw new Refused(400, 'receipt: the length must be no more than 40.');
  if ([...orders.values()].some((order) => order.receipt === receipt)) {
    throw new Refused(400, 'Duplicate request. This request has already been processed.');
  }
  const order = {
    id: id('order'), entity: 'order', amount, amount_paid: 0, amount_due: amount, currency,
    receipt, status: 'created', attempts: 0, notes: [], created_at: now(),
  };
  orders.set(order.id, order);
  return order;
}

function paymentsOf(orderId) {
  if (!orders.has(orderId)) throw new Refused(400, 'The id provided does not exist');
  const items = [...payments.values()].filter((payment) => payment.order_id === orderId);
  return { entity: 'collection', count: items.length, items };
}

function refund(paymentId, key) {
  if (key && refundsByKey.has(key)) return refundsByKey.get(key);
  const payment = payments.get(paymentId);
  if (!payment) throw new Refused(400, 'The id provided does not exist');
  if (payment.status !== 'captured') throw new Refused(400, 'The payment has been fully refunded already');
  Object.assign(payment, { status: 'refunded', amount_refunded: payment.amount, refund_status: 'full' });
  const result = {
    id: id('rfnd'), entity: 'refund', amount: payment.amount, currency: payment.currency,
    payment_id: paymentId, status: 'processed', created_at: now(),
  };
  if (key) refundsByKey.set(key, result);
  return result;
}

/** What happens when somebody pays in the checkout window. */
async function pay({ orderId, outcome = 'captured', amount, webhook = true }) {
  const order = orders.get(orderId);
  if (!order) throw new Refused(400, 'The id provided does not exist');
  const failed = outcome === 'failed';
  const payment = {
    id: id('pay'), entity: 'payment', amount: amount ?? order.amount, currency: order.currency,
    status: outcome, order_id: orderId, method: 'upi', amount_refunded: 0, refund_status: null,
    captured: outcome === 'captured', error_code: failed ? 'BAD_REQUEST_ERROR' : null,
    error_description: failed ? 'Payment failed' : null, created_at: now(),
  };
  payments.set(payment.id, payment);
  order.attempts++;
  if (payment.captured) Object.assign(order, { status: 'paid', amount_paid: payment.amount, amount_due: 0 });
  if (webhook && WEBHOOK_URL) await sendWebhook(payment);
  return {
    razorpay_payment_id: payment.id,
    razorpay_order_id: orderId,
    razorpay_signature: hmac(KEY_SECRET, `${orderId}|${payment.id}`),
  };
}

async function sendWebhook(payment) {
  const body = JSON.stringify({
    entity: 'event', account_id: 'acc_standin', event: `payment.${payment.status}`, contains: ['payment'],
    payload: { payment: { entity: payment } }, created_at: now(),
  });
  const headers = {
    'Content-Type': 'application/json',
    'X-Razorpay-Signature': hmac(WEBHOOK_SECRET, body),
    'x-razorpay-event-id': randomUUID(),
  };
  try {
    const response = await fetch(WEBHOOK_URL, { method: 'POST', headers, body });
    console.log(`webhook payment.${payment.status} -> ${response.status}`);
  } catch (error) {
    console.log(`webhook failed: ${error.message}`);
  }
}

/** Replaces Razorpay's checkout.js with a small window that offers success, failure or closing. */
function checkoutScript(origin) {
  return `window.Razorpay = class {
  constructor(options) { this.options = options; this.listeners = {}; }
  on(event, listener) { this.listeners[event] = listener; }
  open() {
    const o = this.options, box = document.createElement('dialog');
    const line = document.createElement('p');
    line.textContent = 'Pretend payment of ' + o.currency + ' ' + (o.amount / 100).toFixed(2) + ' to ' + o.name;
    box.append(line);
    const button = (label, action) => {
      const b = document.createElement('button');
      b.type = 'button'; b.textContent = label; b.onclick = action; box.append(b, ' ');
    };
    const close = () => { box.close(); box.remove(); };
    const pay = (outcome) => fetch(${JSON.stringify(origin)} + '/stand-in/pay', {
      method: 'POST', body: JSON.stringify({ orderId: o.order_id, outcome }),
    }).then((r) => r.json());
    button('Pay successfully', async () => { const result = await pay('captured'); close(); o.handler(result); });
    button('Fail the payment', async () => {
      await pay('failed');
      this.listeners['payment.failed']?.({ error: { description: 'Payment failed' } });
    });
    button('Close', () => { close(); o.modal?.ondismiss?.(); });
    document.body.append(box); box.showModal();
  }
};`;
}

function requireKey(request) {
  const expected = `Basic ${Buffer.from(`${KEY_ID}:${KEY_SECRET}`).toString('base64')}`;
  if (request.headers.authorization !== expected) throw new Refused(401, 'Authentication failed');
}

async function route(request, body) {
  const { pathname } = new URL(request.url, 'http://localhost');
  const action = `${request.method} ${pathname}`;
  if (action === 'GET /health') return { ok: true };
  if (action === 'POST /stand-in/pay') return pay(body);
  if (action === 'POST /stand-in/fail') return { failuresLeft: (failuresLeft = body.times) };
  if (action === 'GET /stand-in/refunds') return [...refundsByKey.values()];

  requireKey(request);
  if (failuresLeft > 0) {
    failuresLeft--;
    throw new Refused(500, 'The server encountered an error');
  }
  if (action === 'POST /v1/orders') return createOrder(body);
  const forOrder = pathname.match(/^\/v1\/orders\/(\w+)\/payments$/);
  if (request.method === 'GET' && forOrder) return paymentsOf(forOrder[1]);
  const toRefund = pathname.match(/^\/v1\/payments\/(\w+)\/refund$/);
  if (request.method === 'POST' && toRefund) return refund(toRefund[1], request.headers['x-refund-idempotency']);
  throw new Refused(404, 'The requested URL was not found on the server.');
}

createServer(async (request, response) => {
  response.setHeader('Access-Control-Allow-Origin', '*');
  if (request.url === '/v1/checkout.js') {
    response.setHeader('Content-Type', 'text/javascript');
    response.end(checkoutScript(`http://${request.headers.host}`));
    return;
  }
  const chunks = [];
  for await (const chunk of request) chunks.push(chunk);
  response.setHeader('Content-Type', 'application/json');
  try {
    const text = Buffer.concat(chunks).toString();
    response.end(JSON.stringify(await route(request, text ? JSON.parse(text) : {})));
  } catch (error) {
    response.statusCode = error.status ?? 400;
    response.end(JSON.stringify({ error: { code: 'BAD_REQUEST_ERROR', description: error.message } }));
  }
}).listen(Number(PORT), () => console.log(`Razorpay stand-in on port ${PORT}`));
