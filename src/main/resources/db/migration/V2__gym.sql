create table app_user (
    id            bigserial primary key,
    name          varchar(60)  not null,
    email         varchar(120) not null unique,
    password_hash varchar(100) not null,
    role          varchar(10)  not null
);

create table class_template (
    title    varchar(80) primary key,
    trainer  varchar(80) not null,
    at_time  time not null,
    capacity int not null check (capacity > 0)
);
insert into class_template values
    ('Morning Yoga',    'Asha',  '06:30', 20),
    ('Strength Basics', 'Ravi',  '07:30', 15),
    ('Spin Class',      'Meera', '18:00', 12),
    ('HIIT Burn',       'Arjun', '19:00', 16),
    ('Evening Yoga',    'Asha',  '20:00', 20);

create unique index class_slot_unique on class_session (title, starts_at) where not demo;

drop index booking_one_active;
create unique index booking_one_active on booking (session_id, member_email)
    where status in ('PENDING', 'CONFIRMED');

alter table payment alter column status type varchar(16);
alter table payment add column order_id varchar(80), add column gateway_payment_id varchar(80);

create table notification (
    id         bigserial primary key,
    event_id   uuid not null unique,
    email      varchar(120) not null,
    message    varchar(300) not null,
    source     varchar(100) not null,
    created_at timestamptz not null default now()
);
create index notification_by_email on notification (email, id desc);

create table support_message (
    id         bigserial primary key,
    user_id    bigint not null references app_user (id) on delete cascade,
    from_admin boolean not null,
    body       varchar(1000) not null,
    created_at timestamptz not null default now()
);
create index support_by_user on support_message (user_id, id);
