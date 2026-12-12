-- Sign in with Microsoft (later phase L5): Microsoft's permanent id for the person (the "oid" claim), saved the
-- first time an account is matched by email and used from then on, even if the email changes.
ALTER TABLE `users`
  ADD COLUMN `external_id` varchar(100) DEFAULT NULL,
  ADD UNIQUE KEY `uk_users_external_id` (`external_id`);
