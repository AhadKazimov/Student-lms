-- Messages: edit or delete your own within 15 minutes, reports and removal by an admin, a word filter,
-- links to an assessment, and automatic deletion after 6 months.
ALTER TABLE `messages`
  ADD COLUMN `edited_at` datetime DEFAULT NULL,
  ADD COLUMN `deleted_at` datetime DEFAULT NULL,
  ADD COLUMN `removed_by` int DEFAULT NULL,
  ADD COLUMN `removal_reason` varchar(300) DEFAULT NULL,
  ADD COLUMN `assessment_id` int DEFAULT NULL,
  ADD COLUMN `linked_student_id` int DEFAULT NULL,
  ADD KEY `idx_messages_sent_at` (`sent_at`),
  ADD CONSTRAINT `fk_messages_removed_by` FOREIGN KEY (`removed_by`) REFERENCES `users` (`id`) ON DELETE SET NULL,
  ADD CONSTRAINT `fk_messages_assessment` FOREIGN KEY (`assessment_id`) REFERENCES `assessments` (`id`) ON DELETE SET NULL,
  ADD CONSTRAINT `fk_messages_linked_student` FOREIGN KEY (`linked_student_id`) REFERENCES `students` (`id`) ON DELETE SET NULL;

-- A participant reporting a message to the admins. outcome: NULL while open, then REMOVED or DISMISSED.
CREATE TABLE `message_reports` (
  `id` int NOT NULL AUTO_INCREMENT,
  `message_id` int NOT NULL,
  `reported_by` int NOT NULL,
  `reason` varchar(300) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  `resolved_at` datetime DEFAULT NULL,
  `resolved_by` int DEFAULT NULL,
  `outcome` varchar(20) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_message_reports_message_user` (`message_id`, `reported_by`),
  KEY `idx_message_reports_open` (`outcome`, `created_at`),
  CONSTRAINT `fk_message_reports_message` FOREIGN KEY (`message_id`) REFERENCES `messages` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_message_reports_reporter` FOREIGN KEY (`reported_by`) REFERENCES `users` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_message_reports_resolver` FOREIGN KEY (`resolved_by`) REFERENCES `users` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Words and phrases a message may not contain; admins edit the list on the Messages page. A trailing * matches
-- any word starting with it ("idiot*" also catches "idiots").
CREATE TABLE `blocked_words` (
  `id` int NOT NULL AUTO_INCREMENT,
  `word` varchar(100) NOT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_blocked_words_word` (`word`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- A starting list of English swear words and insults. Admins add the Azerbaijani, Russian and other words the
-- university wants blocked.
INSERT INTO `blocked_words` (`word`, `created_at`) VALUES
  ('fuck*', NOW()), ('motherfuck*', NOW()), ('shit*', NOW()), ('bullshit*', NOW()), ('bitch*', NOW()),
  ('bastard*', NOW()), ('asshole*', NOW()), ('dickhead*', NOW()), ('cunt*', NOW()), ('wanker*', NOW()),
  ('whore*', NOW()), ('slut*', NOW()), ('piss off', NOW()), ('screw you', NOW()), ('shut up', NOW()),
  ('idiot*', NOW()), ('moron*', NOW()), ('dumbass*', NOW()), ('retard', NOW()), ('retards', NOW()), ('retarded', NOW()),
  ('loser*', NOW()), ('go to hell', NOW()), ('kill yourself', NOW()), ('i will kill you', NOW());
