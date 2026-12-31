create table app_user (
    id            bigserial primary key,
    name          varchar(60)  not null,
    email         varchar(120) not null unique,
    password_hash varchar(100) not null,
    role          varchar(10)  not null,
    failed_logins int          not null default 0,
    locked_until  timestamptz
);

create table refresh_token (
    token_hash char(64) primary key,
    user_id    bigint      not null references app_user (id) on delete cascade,
    family     uuid        not null,
    expires_at timestamptz not null,
    used_at    timestamptz
);
create index refresh_token_family on refresh_token (family);

-- Bring over accounts created before this service existed, keeping their ids.
do $$
begin
    if to_regclass('public.app_user') is not null then
        insert into app_user (id, name, email, password_hash, role)
        select id, name, email, password_hash, role from public.app_user;
        perform setval(pg_get_serial_sequence('app_user', 'id'), coalesce((select max(id) from app_user), 0) + 1, false);
    end if;
end $$;
