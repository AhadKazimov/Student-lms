-- Students waiting for a seat in a full section, first come first served. When a seat opens, the first who
-- still fits is enrolled and their entry removed (see WaitlistService).
CREATE TABLE `waitlist_entries` (
  `id` int NOT NULL AUTO_INCREMENT,
  `course_section_id` int NOT NULL,
  `student_id` int NOT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_waitlist_student_section` (`student_id`,`course_section_id`),
  KEY `idx_waitlist_section_order` (`course_section_id`,`created_at`,`id`),
  CONSTRAINT `fk_waitlist_section` FOREIGN KEY (`course_section_id`) REFERENCES `course_sections` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_waitlist_student` FOREIGN KEY (`student_id`) REFERENCES `students` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
