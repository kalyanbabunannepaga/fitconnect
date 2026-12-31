-- One pending code per account. Only a hash is kept.
create table login_code (
    user_id    bigint primary key references app_user (id) on delete cascade,
    code_hash  varchar(100) not null,
    expires_at timestamptz  not null,
    attempts   int          not null default 0,
    sent_at    timestamptz  not null default now()
);
