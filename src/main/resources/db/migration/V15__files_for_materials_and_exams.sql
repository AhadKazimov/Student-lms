-- Files can belong to a course material or an exam paper too, not only to handed-in work: exactly one of the three.
ALTER TABLE `submission_files` RENAME TO `stored_files`;
ALTER TABLE `submission_file_contents` RENAME TO `stored_file_contents`;
ALTER TABLE `stored_files`
  MODIFY `submission_id` int DEFAULT NULL,
  ADD COLUMN `material_id` int DEFAULT NULL AFTER `submission_id`,
  ADD COLUMN `exam_submission_id` int DEFAULT NULL AFTER `material_id`,
  RENAME INDEX `idx_submission_files_submission` TO `idx_stored_files_submission`,
  ADD KEY `idx_stored_files_material` (`material_id`),
  ADD KEY `idx_stored_files_exam` (`exam_submission_id`),
  ADD CONSTRAINT `fk_stored_files_material` FOREIGN KEY (`material_id`) REFERENCES `materials` (`id`) ON DELETE CASCADE,
  ADD CONSTRAINT `fk_stored_files_exam` FOREIGN KEY (`exam_submission_id`) REFERENCES `exam_submissions` (`id`) ON DELETE CASCADE;
