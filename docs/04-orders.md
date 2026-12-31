# Phase 4: cart and orders

**The browser is never trusted with prices.** It sends only which items and how many. The server looks up the prices, and also compares its total with the one the customer saw. If they differ, the order is refused with an explanation instead of charging a different amount.

**Two people, one last shirt.** Stock is taken with one statement: "reduce by 1 *where at least 1 is left*". The database runs these one after another, so only one buyer succeeds. Reading the stock first and writing it back afterwards would sell the shirt twice. A test has 30 buyers rush for 5 shirts and checks that exactly 5 succeed.

**All or nothing.** Taking stock and creating the order happen in one transaction. If the third item in a cart is sold out, the first two go straight back.

**One click, one order.** The checkout page makes one random key and sends it with every attempt. If the same key arrives twice, because of a double click or a lost connection, the server returns the first order instead of making another. This is called an idempotency key.

**No waiting forever.** If one order took a shirt then jeans, and another took jeans then a shirt, each could hold what the other needs: a deadlock. Items are always taken in the same order, so this cannot happen.

**Unpaid orders let go of their stock after 15 minutes.** A job checks every minute. Paying, cancelling and expiring all change the status only *if it is still "awaiting payment"*, so when two happen at once exactly one wins, and stock is never returned twice.

**An order is a record, not a link.** Product names and prices are copied into it, so changing a product later never changes what somebody already agreed to pay.

**Orders are private.** Asking for somebody else's order gives "not found", the same as an order that does not exist. Order numbers are random, so they reveal neither other orders nor how much the shop sells.

**The cart lives in the browser**, so people can shop without an account. The price is that it does not follow them to another device.

**Mutation testing checks the tests.** A tool makes small deliberate mistakes in the order code, such as turning "at least" into "more than", and reruns the tests. Any mistake that goes unnoticed is a gap. The first run scored 78% and led to several new tests; it now has to stay above 80%.

## Known limits
- **Ordering is closed on the live site** (`store.orders.open`) until payments work in phase 5. The cart can be used, but not checked out.
- The free server sleeps when nobody visits, and then the clean-up job sleeps too. Expired orders are released shortly after it wakes.
- A person can hold at most 3 unpaid orders, so nobody can reserve the whole shop.
- Delivery is free and only within India. There are no returns or refunds yet.
