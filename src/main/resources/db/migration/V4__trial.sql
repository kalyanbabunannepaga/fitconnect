alter table membership add column trial boolean not null default false;
-- one free trial per member, even if two requests arrive together
create unique index membership_one_trial on membership (member_email) where trial;
