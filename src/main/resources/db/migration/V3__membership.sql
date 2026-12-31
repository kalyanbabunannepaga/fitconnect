create table membership (
    id                 uuid primary key,
    member_email       varchar(120) not null,
    amount_paise       int          not null check (amount_paise >= 0),
    status             varchar(10)  not null,
    order_id           varchar(80),
    gateway_payment_id varchar(80),
    valid_until        timestamptz,
    created_at         timestamptz  not null default now()
);
-- at most one unpaid purchase per member, so a double click reuses it
create unique index membership_one_unpaid on membership (member_email) where status = 'CREATED';
create index membership_by_member on membership (member_email, valid_until);
