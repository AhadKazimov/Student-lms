-- Staff decided that the student may take the course without its prerequisites.
ALTER TABLE `enrollments` ADD COLUMN `prerequisites_waived` tinyint(1) NOT NULL DEFAULT '0';
