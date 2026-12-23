-- The key that authorised a payment. A late copy can then prove itself after the customer has changed phones.
-- Not the signature: it covers the PIN, so together with this row it would allow guessing the PIN without BCrypt.
alter table payments add column device_public_key varchar(500);

-- Best guess for old rows: the sender's current phone. If it is wrong, a late copy gets 403, as it did before.
update payments set device_public_key = accounts.device_public_key from accounts where accounts.vpa = payments.sender_vpa;

alter table payments alter column device_public_key set not null;
