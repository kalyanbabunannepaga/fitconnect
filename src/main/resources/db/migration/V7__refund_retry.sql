-- When a refund that has not gone through is next tried. Null means as soon as the job looks.
alter table payment add column refund_after timestamptz;
