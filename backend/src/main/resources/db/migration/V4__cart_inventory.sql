-- Phase 4: carts, cart items, inventory and stock ledger.

create table carts (
    id            uuid         primary key,
    user_id       uuid references users(id) on delete cascade,
    session_token varchar(255),
    status        varchar(32)  not null default 'ACTIVE',
    expires_at    timestamptz,
    created_at    timestamptz  not null,
    updated_at    timestamptz  not null,
    version       bigint       not null default 0
);
create index idx_carts_user on carts(user_id);
create index idx_carts_session on carts(session_token);

create table cart_items (
    id                   uuid          primary key,
    cart_id              uuid          not null references carts(id) on delete cascade,
    variant_id           uuid          not null references product_variants(id) on delete cascade,
    quantity             int           not null,
    unit_price_snapshot  numeric(19,2) not null,
    added_at             timestamptz   not null,
    created_at           timestamptz   not null,
    updated_at           timestamptz   not null,
    version              bigint        not null default 0
);
create index idx_cart_items_cart on cart_items(cart_id);
create unique index uq_cart_items_cart_variant on cart_items(cart_id, variant_id);

create table inventory_items (
    id                 uuid        primary key,
    variant_id         uuid        not null unique references product_variants(id) on delete cascade,
    quantity_on_hand   int         not null default 0,
    quantity_reserved  int         not null default 0,
    created_at         timestamptz not null,
    updated_at         timestamptz not null,
    version            bigint      not null default 0,
    constraint chk_inventory_non_negative check (quantity_on_hand >= 0 and quantity_reserved >= 0)
);

-- Append-only audit trail of every stock change.
create table stock_movements (
    id             uuid         primary key,
    variant_id     uuid         not null,
    type           varchar(32)  not null,
    quantity_delta int          not null,
    reference_type varchar(64),
    reference_id   uuid,
    note           varchar(512),
    created_by     varchar(255),
    created_at     timestamptz  not null,
    updated_at     timestamptz  not null,
    version        bigint       not null default 0
);
create index idx_stock_movements_variant on stock_movements(variant_id);

create table stock_reservations (
    id             uuid         primary key,
    variant_id     uuid         not null references product_variants(id) on delete cascade,
    quantity       int          not null,
    status         varchar(32)  not null default 'ACTIVE',
    reference_type varchar(64),
    reference_id   uuid,
    expires_at     timestamptz  not null,
    created_at     timestamptz  not null,
    updated_at     timestamptz  not null,
    version        bigint       not null default 0
);
create index idx_reservations_status_expiry on stock_reservations(status, expires_at);
create index idx_reservations_reference on stock_reservations(reference_type, reference_id);
