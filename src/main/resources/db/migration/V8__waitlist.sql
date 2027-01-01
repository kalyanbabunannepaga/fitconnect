-- Who is queueing for a full class, in the order they joined.
create table waitlist (
    id           bigserial primary key,
    session_id   bigint not null references class_session (id) on delete cascade,
    member_email varchar(120) not null,
    created_at   timestamptz not null default now(),
    unique (session_id, member_email)
);
create index waitlist_by_member on waitlist (member_email);
