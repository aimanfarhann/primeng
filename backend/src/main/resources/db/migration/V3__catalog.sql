-- Phase 3: catalog (categories, products, variants, images).

create table categories (
    id          uuid         primary key,
    name        varchar(255) not null,
    slug        varchar(255) not null unique,
    parent_id   uuid references categories(id) on delete set null,
    sort_order  int          not null default 0,
    active      boolean      not null default true,
    created_at  timestamptz  not null,
    updated_at  timestamptz  not null,
    version     bigint       not null default 0
);
create index idx_categories_parent on categories(parent_id);

create table products (
    id           uuid         primary key,
    name         varchar(255) not null,
    slug         varchar(255) not null unique,
    description  text,
    category_id  uuid references categories(id) on delete set null,
    brand        varchar(255),
    status       varchar(32)  not null default 'DRAFT',
    -- Denormalised lowest active-variant price, maintained by the service, so
    -- listing filter/sort by price is a single-table operation.
    min_price    numeric(19,2),
    published_at timestamptz,
    created_at   timestamptz  not null,
    updated_at   timestamptz  not null,
    version      bigint       not null default 0
);
create index idx_products_category on products(category_id);
create index idx_products_status on products(status);

create table product_variants (
    id               uuid           primary key,
    product_id       uuid           not null references products(id) on delete cascade,
    sku              varchar(255)   not null unique,
    attributes       jsonb          not null default '{}'::jsonb,
    price            numeric(19,2)  not null,
    compare_at_price numeric(19,2),
    weight_grams     int            not null default 0,
    active           boolean        not null default true,
    created_at       timestamptz    not null,
    updated_at       timestamptz    not null,
    version          bigint         not null default 0
);
create index idx_variants_product on product_variants(product_id);

create table product_images (
    id          uuid         primary key,
    product_id  uuid         not null references products(id) on delete cascade,
    variant_id  uuid references product_variants(id) on delete set null,
    url         varchar(512) not null,
    alt_text    varchar(255),
    sort_order  int          not null default 0,
    is_primary  boolean      not null default false,
    created_at  timestamptz  not null,
    updated_at  timestamptz  not null,
    version     bigint       not null default 0
);
create index idx_images_product on product_images(product_id);
