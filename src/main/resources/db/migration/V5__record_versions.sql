-- A version number on every record people edit. JPA raises it on each change; a save that starts from an
-- older version is refused (409), so two people editing the same thing cannot silently overwrite each other.
ALTER TABLE `academic_years` ADD COLUMN `version` int NOT NULL DEFAULT '0';
ALTER TABLE `assessments` ADD COLUMN `version` int NOT NULL DEFAULT '0';
ALTER TABLE `buildings` ADD COLUMN `version` int NOT NULL DEFAULT '0';
ALTER TABLE `class_schedules` ADD COLUMN `version` int NOT NULL DEFAULT '0';
ALTER TABLE `classrooms` ADD COLUMN `version` int NOT NULL DEFAULT '0';
ALTER TABLE `course_sections` ADD COLUMN `version` int NOT NULL DEFAULT '0';
ALTER TABLE `courses` ADD COLUMN `version` int NOT NULL DEFAULT '0';
ALTER TABLE `materials` ADD COLUMN `version` int NOT NULL DEFAULT '0';
ALTER TABLE `semesters` ADD COLUMN `version` int NOT NULL DEFAULT '0';
ALTER TABLE `submissions` ADD COLUMN `version` int NOT NULL DEFAULT '0';
ALTER TABLE `users` ADD COLUMN `version` int NOT NULL DEFAULT '0';
