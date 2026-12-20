-- When the student and their teachers were last warned that the student's absences in this course passed the
-- limit; cleared when the share of absences falls below it again, so a later rise warns again.
ALTER TABLE `enrollments` ADD COLUMN `attendance_warned_at` datetime DEFAULT NULL AFTER `letter_grade`;
