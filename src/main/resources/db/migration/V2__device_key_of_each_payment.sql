alter table payments add column device_public_key varchar(500);

update payments set device_public_key = accounts.device_public_key from accounts where accounts.vpa = payments.sender_vpa;

alter table payments alter column device_public_key set not null;
