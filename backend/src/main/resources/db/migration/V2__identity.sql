-- Phase 2: address book + password reset tokens.

create table addresses (
    id                   uuid         primary key,
    user_id              uuid         not null references users(id) on delete cascade,
    recipient_name       varchar(255) not null,
    phone                varchar(32)  not null,
    line1                varchar(255) not null,
    line2                varchar(255),
    city                 varchar(128) not null,
    state                varchar(128) not null,
    postcode             varchar(16)  not null,
    country              varchar(64)  not null default 'Malaysia',
    is_default_shipping  boolean      not null default false,
    is_default_billing   boolean      not null default false,
    created_at           timestamptz  not null,
    updated_at           timestamptz  not null,
    version              bigint       not null default 0
);
create index idx_addresses_user on addresses(user_id);

create table password_reset_tokens (
    id          uuid         primary key,
    user_id     uuid         not null references users(id) on delete cascade,
    token       varchar(255) not null unique,
    expires_at  timestamptz  not null,
    used_at     timestamptz,
    created_at  timestamptz  not null,
    updated_at  timestamptz  not null,
    version     bigint       not null default 0
);
create index idx_reset_tokens_user on password_reset_tokens(user_id);
