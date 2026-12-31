-- Our order's counterpart at Razorpay. There is exactly one per order, however often payment is tried.
create table payment_order (
    order_id          uuid primary key references customer_order (id),
    razorpay_order_id varchar(40) not null unique,
    amount_paise      bigint      not null check (amount_paise > 0),
    created_at        timestamptz not null default now(),
    checked_at        timestamptz not null default now()
);

create index payment_order_checked_idx on payment_order (checked_at);

-- Money that arrived. The primary key makes sure each payment counts once.
create table payment (
    id           varchar(40) primary key,
    order_id     uuid        not null references customer_order (id),
    amount_paise bigint      not null,
    currency     varchar(3)  not null,
    status       varchar(20) not null check (status in ('ACCEPTED', 'REFUND_DUE', 'REFUNDED')),
    refund_id    varchar(40),
    created_at   timestamptz not null default now()
);

create index payment_order_idx on payment (order_id);
create index payment_refund_due_idx on payment (created_at) where status = 'REFUND_DUE';

create table webhook_event (
    id          varchar(100) primary key,
    received_at timestamptz not null default now()
);

create index webhook_event_received_idx on webhook_event (received_at);
