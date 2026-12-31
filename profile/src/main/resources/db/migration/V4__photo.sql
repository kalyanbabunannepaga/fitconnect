-- a small JPEG as a data URL; the service checks it before saving
alter table app_user add column photo text;
