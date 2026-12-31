-- A cancelled class is kept, so bookings and history still point at it and it is not generated again.
alter table class_session add column cancelled boolean not null default false;
