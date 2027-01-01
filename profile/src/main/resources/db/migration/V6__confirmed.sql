-- true once the owner has proved the email address with a code; accounts made before this are asked once
alter table app_user add column confirmed boolean not null default false;
