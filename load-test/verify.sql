-- After the load test: what must hold in the data (scripts/load-test.ps1 checks each value is as named).
SELECT 'sections_over_capacity', COUNT(*) FROM (
  SELECT s.id FROM course_sections s JOIN enrollments e ON e.course_section_id = s.id AND e.status = 'ACTIVE'
  GROUP BY s.id, s.capacity HAVING COUNT(*) > s.capacity) x;
SELECT 'double_enrollments', COUNT(*) FROM (
  SELECT student_id, course_section_id FROM enrollments GROUP BY student_id, course_section_id HAVING COUNT(*) > 1) x;
SELECT 'enrollments', COUNT(*) FROM enrollments;
SELECT 'full_sections', COUNT(*) FROM (
  SELECT s.id FROM course_sections s JOIN enrollments e ON e.course_section_id = s.id AND e.status = 'ACTIVE'
  GROUP BY s.id, s.capacity HAVING COUNT(*) = s.capacity) x;
SELECT 'students_with_three', COUNT(*) FROM (
  SELECT student_id FROM enrollments GROUP BY student_id HAVING COUNT(*) = 3) x;
