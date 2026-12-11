-- HISTORY ONLY: this change is part of Flyway's V1 baseline. Do not run it on a database Flyway manages.
-- One feedback per student, teacher and course section.
-- Applied to the local lms_db on 2026-12-11.
-- Run on any other copy of the database (the app uses ddl-auto=validate,
-- so it does not change the schema itself).

-- 1. Find duplicates first (keep the earliest row of each group):
--    SELECT student_id, teacher_id, course_section_id, COUNT(*) n
--    FROM teacher_feedback GROUP BY 1, 2, 3 HAVING n > 1;

-- 2. Remove later duplicates, keeping the row with the lowest id:
DELETE f FROM teacher_feedback f
JOIN teacher_feedback keep
  ON keep.student_id = f.student_id
 AND keep.teacher_id = f.teacher_id
 AND keep.course_section_id = f.course_section_id
 AND keep.id < f.id;

-- 3. Add the constraint:
ALTER TABLE teacher_feedback
  ADD CONSTRAINT uk_feedback_student_teacher_section
  UNIQUE (student_id, teacher_id, course_section_id);
