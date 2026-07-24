-- Phase 15: store operations — low-stock threshold + admin audit log.

alter table inventory_items add column low_stock_threshold int not null default 5;

-- Append-only audit trail of admin mutations.
create table admin_audit_log (
    id            uuid          primary key,
    admin_user_id uuid,
    admin_email   varchar(320),
    action        varchar(16)   not null,   -- HTTP method
    path          varchar(512)  not null,
    entity_type   varchar(64),
    entity_id     varchar(128),
    status_code   int,
    ip            varchar(64),
    detail        jsonb,
    created_at    timestamptz   not null,
    updated_at    timestamptz   not null,
    version       bigint        not null default 0
);
create index idx_audit_created on admin_audit_log (created_at desc);
create index idx_audit_admin on admin_audit_log (admin_user_id);
create index idx_audit_entity on admin_audit_log (entity_type, entity_id);
