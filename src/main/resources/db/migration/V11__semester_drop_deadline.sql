-- The last day students may drop a course of this semester themselves. Empty: app.enrollment.drop-days after the
-- semester starts (14 by default).
ALTER TABLE `semesters`
  ADD COLUMN `drop_deadline` date DEFAULT NULL AFTER `end_date`;
