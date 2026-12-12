-- A section's final grades, once the teacher submits them, are locked until an admin reopens the section.
-- grades_submitted_at is null while grades are still open.
ALTER TABLE `course_sections`
  ADD COLUMN `grades_submitted_at` datetime DEFAULT NULL,
  ADD COLUMN `grades_submitted_by` int DEFAULT NULL,
  ADD CONSTRAINT `fk_course_sections_grades_submitted_by` FOREIGN KEY (`grades_submitted_by`) REFERENCES `users` (`id`);
