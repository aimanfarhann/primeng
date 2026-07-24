-- Phase 14: customer-initiated returns (RMA).

create table return_requests (
    id            uuid          primary key,
    order_id      uuid          not null references orders (id) on delete cascade,
    status        varchar(16)   not null default 'REQUESTED',  -- REQUESTED|APPROVED|REJECTED|RECEIVED|REFUNDED|CANCELLED
    reason        varchar(32)   not null,                      -- DAMAGED|WRONG_ITEM|NOT_AS_DESCRIBED|CHANGED_MIND|OTHER
    customer_note text,
    admin_note    text,
    refund_amount numeric(19, 2),
    requested_at  timestamptz   not null,
    created_at    timestamptz   not null,
    updated_at    timestamptz   not null,
    version       bigint        not null default 0
);
create index idx_return_requests_order on return_requests (order_id);
create index idx_return_requests_status on return_requests (status);

create table return_request_items (
    id                uuid        primary key,
    return_request_id uuid        not null references return_requests (id) on delete cascade,
    order_item_id     uuid        not null references order_items (id),
    quantity          int         not null check (quantity > 0),
    created_at        timestamptz not null,
    updated_at        timestamptz not null,
    version           bigint      not null default 0
);
create index idx_return_items_request on return_request_items (return_request_id);
create index idx_return_items_order_item on return_request_items (order_item_id);

create table return_status_history (
    id                uuid        primary key,
    return_request_id uuid        not null references return_requests (id) on delete cascade,
    from_status       varchar(16),
    to_status         varchar(16) not null,
    changed_by        varchar(255),
    note              text,
    created_at        timestamptz not null,
    updated_at        timestamptz not null,
    version           bigint      not null default 0
);
create index idx_return_history_request on return_status_history (return_request_id);
