-- What a user is told inside the app (the bell), whether or not email is on. Texts are kept in English and
-- translated when they are read.
CREATE TABLE `notifications` (
  `id` int NOT NULL AUTO_INCREMENT,
  `user_id` int NOT NULL,
  `kind` varchar(40) NOT NULL,
  `title` varchar(500) NOT NULL,
  `text` text NOT NULL,
  `path` varchar(200) NOT NULL,
  `thread_key` varchar(100) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  `read_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_notifications_unread` (`user_id`,`read_at`),
  KEY `idx_notifications_thread` (`user_id`,`thread_key`,`created_at`),
  KEY `idx_notifications_created` (`created_at`),
  CONSTRAINT `fk_notifications_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
