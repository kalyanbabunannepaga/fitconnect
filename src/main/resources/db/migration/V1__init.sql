create table class_session (
    id        bigserial primary key,
    title     varchar(80) not null,
    trainer   varchar(80) not null,
    starts_at timestamptz not null,
    capacity  int not null check (capacity > 0),
    booked    int not null default 0,
    demo      boolean not null default false,
    check (booked between 0 and capacity)
);

create table booking (
    id           uuid primary key,
    session_id   bigint not null references class_session (id) on delete cascade,
    member_email varchar(120) not null,
    status       varchar(12) not null,
    created_at   timestamptz not null default now()
);
-- one active booking per member per class
create unique index booking_one_active on booking (session_id, member_email) where status = 'CONFIRMED';

create table payment (
    id           uuid primary key,
    booking_id   uuid not null unique references booking (id) on delete cascade,
    amount_paise int not null check (amount_paise >= 0),
    status       varchar(12) not null,
    created_at   timestamptz not null default now()
);

create table idempotency_request (
    idem_key     varchar(100) primary key,
    request_hash varchar(64) not null,
    booking_id   uuid references booking (id) on delete cascade
);

create table outbox_event (
    id              bigserial primary key,
    event_type      varchar(40) not null,
    aggregate_id    uuid not null,
    payload         text not null,
    status          varchar(10) not null default 'PENDING',
    attempts        int not null default 0,
    next_attempt_at timestamptz not null default now(),
    last_error      varchar(500)
);
create index outbox_due on outbox_event (next_attempt_at) where status = 'PENDING';

insert into class_session (title, trainer, starts_at, capacity) values
    ('Morning Yoga',     'Asha',  now() + interval '30 days', 20),
    ('Strength Basics',  'Ravi',  now() + interval '31 days', 15),
    ('Spin Class',       'Meera', now() + interval '32 days', 12);
