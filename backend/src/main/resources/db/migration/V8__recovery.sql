-- Phase 12: recovery features — abandoned-cart reminders, back-in-stock alerts, wishlist.

-- One reminder per cart per abandonment; a converted cart is never reminded.
alter table carts add column reminder_sent_at timestamptz;

-- Back-in-stock subscriptions. Works for guests (email captured). Fires once per alert.
create table stock_alerts (
    id          uuid          primary key,
    variant_id  uuid          not null references product_variants (id) on delete cascade,
    email       varchar(320)  not null,
    status      varchar(16)   not null default 'WAITING',   -- WAITING | SENT
    created_at  timestamptz   not null,
    updated_at  timestamptz   not null,
    version     bigint        not null default 0,
    constraint uq_stock_alert_variant_email unique (variant_id, email)
);
create index idx_stock_alerts_variant_status on stock_alerts (variant_id, status);

-- Per-user wishlist (single list). One row per (user, variant).
create table wishlist_items (
    id          uuid          primary key,
    user_id     uuid          not null references users (id) on delete cascade,
    variant_id  uuid          not null references product_variants (id) on delete cascade,
    created_at  timestamptz   not null,
    updated_at  timestamptz   not null,
    version     bigint        not null default 0,
    constraint uq_wishlist_user_variant unique (user_id, variant_id)
);
create index idx_wishlist_user on wishlist_items (user_id);
