-- Email notifications (later phase L4).
-- email_outbox: an email is written here in the same transaction as the change it is about, and a background
-- job sends it. user_id has no foreign key, like the audit log: the outbox keeps its history.
-- thread_key groups emails that should not repeat (one per conversation per hour, one reminder per assessment).
CREATE TABLE `email_outbox` (
  `id` int NOT NULL AUTO_INCREMENT,
  `user_id` int DEFAULT NULL,
  `to_address` varchar(255) NOT NULL,
  `kind` varchar(40) NOT NULL,
  `subject` varchar(200) NOT NULL,
  `body` text,
  `thread_key` varchar(100) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  `send_after` datetime NOT NULL,
  `attempts` int NOT NULL DEFAULT '0',
  `last_error` varchar(500) DEFAULT NULL,
  `sent_at` datetime DEFAULT NULL,
  `failed_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_email_outbox_due` (`sent_at`,`failed_at`,`send_after`),
  KEY `idx_email_outbox_thread` (`user_id`,`thread_key`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- The kinds of email a user has turned off (none by default). Account emails cannot be turned off.
CREATE TABLE `email_opt_outs` (
  `user_id` int NOT NULL,
  `kind` varchar(40) NOT NULL,
  PRIMARY KEY (`user_id`,`kind`),
  CONSTRAINT `fk_email_opt_outs_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
