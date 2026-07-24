-- Phase 10: transactional-email outbox + shipment tracking on orders.

-- Persistent outbox. A row is written in the same transaction as the triggering
-- business event; a scheduled job drains PENDING rows with exponential backoff.
create table notification_outbox (
    id               uuid          primary key,
    type             varchar(64)   not null,
    recipient        varchar(320)  not null,
    subject          varchar(255)  not null,
    payload          jsonb         not null,
    status           varchar(16)   not null default 'PENDING',   -- PENDING | SENDING | SENT | FAILED
    attempts         int           not null default 0,
    next_attempt_at  timestamptz   not null,
    last_error       text,
    created_at       timestamptz   not null,
    updated_at       timestamptz   not null,
    version          bigint        not null default 0
);
create index idx_outbox_due on notification_outbox (status, next_attempt_at);

-- Shipment tracking. Required by the admin transition to SHIPPED (enforced in code).
alter table orders add column carrier         varchar(64);
alter table orders add column tracking_number varchar(128);
