-- Phase 13: discovery — full-text search, trigram fallback, collections, recently-viewed.

-- Denormalised category name so a single-row generated tsvector can weight it (C).
-- Maintained by ProductService on create/update and by CategoryService on rename.
alter table products add column category_name varchar(255);
update products p set category_name = c.name from categories c where c.id = p.category_id;

-- Weighted full-text vector (name A, brand B, category C, description D). The
-- two-arg to_tsvector with a constant config is immutable, so a STORED generated
-- column is allowed.
alter table products add column search_vector tsvector generated always as (
    setweight(to_tsvector('english', coalesce(name, '')), 'A') ||
    setweight(to_tsvector('english', coalesce(brand, '')), 'B') ||
    setweight(to_tsvector('english', coalesce(category_name, '')), 'C') ||
    setweight(to_tsvector('english', coalesce(description, '')), 'D')
) stored;
create index idx_products_search on products using gin (search_vector);

-- Trigram similarity for typo-tolerant fallback + prefix autocomplete.
create extension if not exists pg_trgm;
create index idx_products_name_trgm on products using gin (name gin_trgm_ops);

-- Merchandising collections with manual, ordered membership.
create table collections (
    id          uuid          primary key,
    name        varchar(255)  not null,
    slug        varchar(255)  not null unique,
    description text,
    hero_image  varchar(1024),
    sort_order  int           not null default 0,
    active      boolean       not null default true,
    created_at  timestamptz   not null,
    updated_at  timestamptz   not null,
    version     bigint        not null default 0
);
create table collection_products (
    id            uuid        primary key,
    collection_id uuid        not null references collections (id) on delete cascade,
    product_id    uuid        not null references products (id) on delete cascade,
    position      int         not null default 0,
    created_at    timestamptz not null,
    updated_at    timestamptz not null,
    version       bigint      not null default 0,
    constraint uq_collection_product unique (collection_id, product_id)
);
create index idx_collection_products_collection on collection_products (collection_id, position);

-- Server-side recently-viewed (merged from guest localStorage on login).
create table recently_viewed (
    id         uuid        primary key,
    user_id    uuid        not null references users (id) on delete cascade,
    product_id uuid        not null references products (id) on delete cascade,
    viewed_at  timestamptz not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    version    bigint      not null default 0,
    constraint uq_recently_viewed unique (user_id, product_id)
);
create index idx_recently_viewed_user on recently_viewed (user_id, viewed_at desc);
