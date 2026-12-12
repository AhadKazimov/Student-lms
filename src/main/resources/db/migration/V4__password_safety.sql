-- must_change_password: the user may only change their password until they do (set by a one-time code).
-- password_changed_at: login tokens issued before it are refused, which ends other sessions.
-- reset_code_hash / reset_code_expires_at: a one-time login code issued by an admin (only its hash is kept).
ALTER TABLE `users`
  ADD COLUMN `must_change_password` tinyint(1) NOT NULL DEFAULT '0',
  ADD COLUMN `password_changed_at` datetime DEFAULT NULL,
  ADD COLUMN `reset_code_hash` varchar(100) DEFAULT NULL,
  ADD COLUMN `reset_code_expires_at` datetime DEFAULT NULL;
