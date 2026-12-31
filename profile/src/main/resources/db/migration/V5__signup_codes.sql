-- codes that prove an email address before its account exists
create table signup_code (
    email      varchar(120) primary key,
    code_hash  varchar(100) not null,
    expires_at timestamptz  not null,
    attempts   int          not null default 0,
    sent_at    timestamptz  not null default now()
);
