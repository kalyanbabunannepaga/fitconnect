-- Accounts now belong to the Profile service, so a message carries the member's name and email itself.
alter table support_message add column member_name varchar(60), add column member_email varchar(120);
update support_message s set member_name = u.name, member_email = u.email from app_user u where u.id = s.user_id;
alter table support_message alter column member_name set not null, alter column member_email set not null;
alter table support_message drop constraint support_message_user_id_fkey;
