create table account (
    id            uuid primary key,
    email         varchar(254) not null,
    full_name     varchar(100) not null,
    password_hash varchar(255) not null,
    role          varchar(20)  not null,
    created_at    timestamptz  not null default now(),
    constraint account_email_key unique (email),
    constraint account_email_lowercase check (email = lower(email)),
    constraint account_role_valid check (role in ('CUSTOMER', 'ADMIN'))
);

create table rate_limit (
    bucket         varchar(100) primary key,
    hits           integer      not null,
    window_ends_at timestamptz  not null
);

create index rate_limit_window_ends_at_idx on rate_limit (window_ends_at);
