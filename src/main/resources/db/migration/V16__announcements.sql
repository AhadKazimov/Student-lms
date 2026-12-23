-- What a teacher tells a whole section at once. Shown to its students, newest first.
CREATE TABLE `announcements` (
  `id` int NOT NULL AUTO_INCREMENT,
  `course_section_id` int NOT NULL,
  `teacher_id` int NOT NULL,
  `title` varchar(200) NOT NULL,
  `body` text NOT NULL,
  `created_at` datetime NOT NULL,
  `edited_at` datetime DEFAULT NULL,
  `version` int NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  KEY `idx_announcements_section_time` (`course_section_id`,`created_at`,`id`),
  KEY `idx_announcements_teacher` (`teacher_id`),
  CONSTRAINT `fk_announcements_section` FOREIGN KEY (`course_section_id`) REFERENCES `course_sections` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_announcements_teacher` FOREIGN KEY (`teacher_id`) REFERENCES `teachers` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
