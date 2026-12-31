create table product (
    id          uuid primary key,
    slug        varchar(160)  not null unique,
    name        varchar(120)  not null,
    description varchar(4000) not null,
    category    varchar(20)   not null,
    price_paise bigint        not null check (price_paise between 100 and 100000000),
    status      varchar(20)   not null check (status in ('DRAFT', 'ACTIVE', 'ARCHIVED')),
    version     integer       not null,
    created_at  timestamptz   not null default now(),
    search      tsvector generated always as (
        setweight(to_tsvector('english', name), 'A') || setweight(to_tsvector('english', description), 'B')
    ) stored
);

create index product_search_idx on product using gin (search);
create index product_newest_idx on product (status, created_at desc, id);

create table product_variant (
    id         uuid primary key,
    product_id uuid        not null references product (id),
    size       varchar(10) not null,
    colour     varchar(30) not null,
    -- The last line of defence against overselling: the database refuses negative stock.
    stock      integer     not null check (stock between 0 and 100000)
);

create unique index product_variant_unique_idx on product_variant (product_id, size, lower(colour));

create table product_image (
    id         uuid primary key,
    product_id uuid         not null references product (id),
    file_id    uuid         not null unique,
    alt_text   varchar(200) not null,
    position   integer      not null
);

create index product_image_product_idx on product_image (product_id, position, id);
