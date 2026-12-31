create table customer_order (
    id              uuid primary key,
    number          varchar(12)  not null unique,
    account_id      uuid         not null references account (id),
    -- Sent by the browser once per checkout, so a double click cannot create a second order.
    idempotency_key uuid         not null,
    status          varchar(20)  not null check (status in
        ('AWAITING_PAYMENT', 'PAID', 'PACKED', 'SHIPPED', 'DELIVERED', 'CANCELLED', 'EXPIRED')),
    total_paise     bigint       not null check (total_paise > 0),
    recipient       varchar(100) not null,
    phone           varchar(10)  not null,
    address_line1   varchar(200) not null,
    address_line2   varchar(200) not null,
    city            varchar(100) not null,
    state           varchar(60)  not null,
    pincode         varchar(6)   not null,
    created_at      timestamptz  not null default now(),
    expires_at      timestamptz  not null,
    constraint customer_order_once unique (account_id, idempotency_key)
);

create index customer_order_account_idx on customer_order (account_id, created_at desc);
create index customer_order_newest_idx on customer_order (created_at desc);
create index customer_order_expiry_idx on customer_order (expires_at) where status = 'AWAITING_PAYMENT';

-- Name and price are copied from the product, so an old order never changes when the product does.
create table order_line (
    order_id         uuid         not null references customer_order (id),
    variant_id       uuid         not null references product_variant (id),
    product_name     varchar(120) not null,
    size             varchar(10)  not null,
    colour           varchar(30)  not null,
    unit_price_paise bigint       not null check (unit_price_paise > 0),
    quantity         integer      not null check (quantity between 1 and 10),
    primary key (order_id, variant_id)
);
