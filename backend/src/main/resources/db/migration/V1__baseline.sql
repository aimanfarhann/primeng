-- V1 baseline: identity schema for the aligned application.
-- Flyway owns the schema from here on; Hibernate runs in validate mode.

create table users (
    id                uuid         primary key,
    name              varchar(255) not null,
    email             varchar(255) not null unique,
    password_hash     varchar(255) not null,
    role              varchar(32)  not null,
    status            varchar(32)  not null,
    email_verified_at timestamptz,
    created_at        timestamptz  not null,
    updated_at        timestamptz  not null,
    version           bigint       not null default 0
);
