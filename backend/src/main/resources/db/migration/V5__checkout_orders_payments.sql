-- Phase 5: promotions, shipping, orders, payments, idempotency.

create table coupons (
    id            uuid          primary key,
    code          varchar(64)   not null unique,
    type          varchar(16)   not null,            -- PERCENT | FIXED
    value         numeric(19,2) not null,
    min_subtotal  numeric(19,2) not null default 0,
    max_discount  numeric(19,2),
    starts_at     timestamptz,
    ends_at       timestamptz,
    usage_limit   int,
    usage_count   int           not null default 0,
    per_user_limit int,
    active        boolean       not null default true,
    created_at    timestamptz   not null,
    updated_at    timestamptz   not null,
    version       bigint        not null default 0
);

create table coupon_redemptions (
    id               uuid          primary key,
    coupon_id        uuid          not null references coupons(id) on delete cascade,
    order_id         uuid          not null,
    user_id          uuid,
    discount_applied numeric(19,2) not null,
    created_at       timestamptz   not null,
    updated_at       timestamptz   not null,
    version          bigint        not null default 0
);
create index idx_redemptions_coupon on coupon_redemptions(coupon_id);
create index idx_redemptions_user on coupon_redemptions(user_id);

create table shipping_rates (
    id               uuid          primary key,
    name             varchar(255)  not null,
    region           varchar(16)   not null,          -- WEST_MY | EAST_MY
    min_weight_grams int           not null default 0,
    max_weight_grams int           not null,
    price            numeric(19,2) not null,
    estimated_days   int           not null default 3,
    created_at       timestamptz   not null,
    updated_at       timestamptz   not null,
    version          bigint        not null default 0
);

create table orders (
    id              uuid          primary key,
    order_number    varchar(32)   not null unique,
    user_id         uuid,
    customer_email  varchar(255)  not null,
    status          varchar(32)   not null,
    subtotal        numeric(19,2) not null,
    discount_total  numeric(19,2) not null default 0,
    shipping_total  numeric(19,2) not null default 0,
    tax_total       numeric(19,2) not null default 0,
    grand_total     numeric(19,2) not null,
    currency        varchar(8)    not null default 'MYR',
    shipping_address jsonb,
    billing_address  jsonb,
    coupon_code     varchar(64),
    placed_at       timestamptz,
    notes           varchar(1000),
    created_at      timestamptz   not null,
    updated_at      timestamptz   not null,
    version         bigint        not null default 0
);
create index idx_orders_user on orders(user_id);
create index idx_orders_status on orders(status);

create table order_items (
    id                          uuid          primary key,
    order_id                    uuid          not null references orders(id) on delete cascade,
    variant_id                  uuid          not null,
    sku_snapshot                varchar(255)  not null,
    product_name_snapshot       varchar(255)  not null,
    variant_attributes_snapshot jsonb         not null default '{}'::jsonb,
    unit_price                  numeric(19,2) not null,
    quantity                    int           not null,
    line_total                  numeric(19,2) not null,
    created_at                  timestamptz   not null,
    updated_at                  timestamptz   not null,
    version                     bigint        not null default 0
);
create index idx_order_items_order on order_items(order_id);

create table order_status_history (
    id          uuid         primary key,
    order_id    uuid         not null references orders(id) on delete cascade,
    from_status varchar(32),
    to_status   varchar(32)  not null,
    changed_by  varchar(255),
    reason      varchar(512),
    created_at  timestamptz  not null,
    updated_at  timestamptz  not null,
    version     bigint       not null default 0
);
create index idx_status_history_order on order_status_history(order_id);

create table payments (
    id                  uuid          primary key,
    order_id            uuid          not null references orders(id) on delete cascade,
    provider            varchar(64)   not null,
    provider_payment_id varchar(255),
    method              varchar(64),
    amount              numeric(19,2) not null,
    currency            varchar(8)    not null default 'MYR',
    status              varchar(32)   not null,
    idempotency_key     varchar(255)  unique,
    raw_payload         jsonb,
    paid_at             timestamptz,
    created_at          timestamptz   not null,
    updated_at          timestamptz   not null,
    version             bigint        not null default 0
);
create index idx_payments_order on payments(order_id);

create table payment_webhook_events (
    id                uuid         primary key,
    provider          varchar(64)  not null,
    provider_event_id varchar(255) not null unique,
    payload           text,
    received_at       timestamptz  not null,
    processed_at      timestamptz,
    processing_error  varchar(1000),
    created_at        timestamptz  not null,
    updated_at        timestamptz  not null,
    version           bigint       not null default 0
);

create table idempotency_keys (
    id            uuid         primary key,
    idem_key      varchar(255) not null,
    scope         varchar(64)  not null,
    request_hash  varchar(128) not null,
    response_body text,
    response_status int         not null,
    created_at    timestamptz  not null,
    updated_at    timestamptz  not null,
    version       bigint       not null default 0,
    constraint uq_idem_key_scope unique (idem_key, scope)
);

-- Seed West/East Malaysia flat-rate shipping tiers.
insert into shipping_rates (id, name, region, min_weight_grams, max_weight_grams, price, estimated_days, created_at, updated_at, version) values
    (gen_random_uuid(), 'West Malaysia — Standard', 'WEST_MY', 0,    1000,   8.00, 3, now(), now(), 0),
    (gen_random_uuid(), 'West Malaysia — Standard', 'WEST_MY', 1001, 5000,  12.00, 3, now(), now(), 0),
    (gen_random_uuid(), 'West Malaysia — Bulky',    'WEST_MY', 5001, 1000000, 20.00, 4, now(), now(), 0),
    (gen_random_uuid(), 'East Malaysia — Standard', 'EAST_MY', 0,    1000,  15.00, 5, now(), now(), 0),
    (gen_random_uuid(), 'East Malaysia — Standard', 'EAST_MY', 1001, 5000,  25.00, 5, now(), now(), 0),
    (gen_random_uuid(), 'East Malaysia — Bulky',    'EAST_MY', 5001, 1000000, 45.00, 7, now(), now(), 0);

-- Seed a couple of demo coupons.
insert into coupons (id, code, type, value, min_subtotal, max_discount, usage_limit, per_user_limit, active, created_at, updated_at, version) values
    (gen_random_uuid(), 'WELCOME10', 'PERCENT', 10.00, 50.00, 30.00, 1000, 1, true, now(), now(), 0),
    (gen_random_uuid(), 'SAVE20',    'FIXED',   20.00, 150.00, null, 500, 5, true, now(), now(), 0);
