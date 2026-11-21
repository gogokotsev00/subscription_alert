create table app_user
(
    id                  bigint generated always as identity primary key,
    username            varchar(100) not null unique,
    password_hash       varchar(255) not null,
    email               varchar(255),
    currency            varchar(3)   not null default 'EUR',
    time_zone           varchar(64)  not null default 'UTC',
    warning_days        integer      not null default 14 check (warning_days between 0 and 365),
    danger_days         integer      not null default 7 check (danger_days between 0 and 365),
    critical_days       integer      not null default 3 check (critical_days between 0 and 365),
    email_notifications boolean      not null default false,
    created_at          timestamptz  not null default now(),
    check (critical_days <= danger_days and danger_days <= warning_days)
);

create table category
(
    id       bigint generated always as identity primary key,
    owner_id bigint       not null references app_user (id) on delete cascade,
    name     varchar(100) not null,
    color    varchar(7)   not null default '#64748b',
    unique (owner_id, name)
);

create table recurring_item
(
    id              bigint generated always as identity primary key,
    owner_id        bigint         not null references app_user (id) on delete cascade,
    category_id     bigint         references category (id) on delete set null,
    kind            varchar(20)    not null check (kind in ('INCOME', 'BILL', 'SUBSCRIPTION')),
    name            varchar(150)   not null,
    amount          numeric(12, 2) not null check (amount >= 0),
    billing_cycle   varchar(10)    not null check (billing_cycle in ('MONTHLY', 'YEARLY')),
    start_date      date           not null,
    expiration_date date,
    active          boolean        not null default true,
    notes           varchar(2000),
    url             varchar(500),
    version         bigint         not null default 0,
    created_at      timestamptz    not null default now(),
    updated_at      timestamptz    not null default now(),
    check (expiration_date is null or expiration_date > start_date)
);

create index recurring_item_owner_idx on recurring_item (owner_id);

create table notification
(
    id             bigint generated always as identity primary key,
    owner_id       bigint        not null references app_user (id) on delete cascade,
    item_id        bigint        not null references recurring_item (id) on delete cascade,
    type           varchar(30)   not null check (type in ('UPCOMING_PAYMENT', 'EXPIRING')),
    due_date       date          not null,
    title          varchar(200)  not null,
    message        varchar(1000) not null,
    amount         numeric(12, 2),
    read_at        timestamptz,
    email_status   varchar(10)   not null default 'SKIPPED'
        check (email_status in ('PENDING', 'SENT', 'FAILED', 'SKIPPED')),
    email_attempts integer       not null default 0,
    created_at     timestamptz   not null default now(),
    unique (item_id, type, due_date)
);

create index notification_owner_idx on notification (owner_id, created_at desc);
