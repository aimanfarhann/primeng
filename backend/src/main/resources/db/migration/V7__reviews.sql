-- Phase 11: product reviews + rating aggregates.

create table reviews (
    id          uuid          primary key,
    product_id  uuid          not null references products (id) on delete cascade,
    user_id     uuid          not null references users (id) on delete cascade,
    order_id    uuid,
    rating      int           not null check (rating between 1 and 5),
    title       varchar(255),
    body        text,
    status      varchar(16)   not null default 'PENDING',   -- PENDING | APPROVED | REJECTED
    created_at  timestamptz   not null,
    updated_at  timestamptz   not null,
    version     bigint        not null default 0,
    constraint uq_review_product_user unique (product_id, user_id)
);
create index idx_reviews_product_status on reviews (product_id, status);
create index idx_reviews_user on reviews (user_id);

-- Denormalised aggregates, maintained transactionally on approve/reject/edit/delete.
alter table products add column rating_average numeric(3, 2) not null default 0;
alter table products add column rating_count   int           not null default 0;
