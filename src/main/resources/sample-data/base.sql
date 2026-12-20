-- What the sample data (seed.sql) builds on: an academic year with its current semester, the Computer
-- Engineering department with Software Engineering, room 101 in the Main Building, teacher Nigar Huseynova,
-- student Ali Valiyev, and CS101 section A (Mondays 09:00 in room 101) taught by Nigar with Ali enrolled. Each row is added only when it is missing, so on a database that
-- already has them nothing changes. New accounts get the sample password (@hash, set by SampleDataLoader).
-- Dates: written for a term that started on 1 September 2026, seen from the week of 14 December 2026. Every date
-- is moved by whole weeks (@shift) so that this week is the week of loading (@today, set by SampleDataLoader):
-- weekdays stay right for the timetable and attendance. The year and semester are named after the moved dates.
SET @shift = 7 * FLOOR(DATEDIFF(@today, '2026-12-14') / 7);
SET @term_start = DATE_ADD('2026-09-01', INTERVAL @shift DAY);
SET @sem_name = CONCAT(CASE WHEN MONTH(@term_start) >= 8 THEN 'Fall' WHEN MONTH(@term_start) >= 6 THEN 'Summer' ELSE 'Spring' END,
                       ' ', YEAR(@term_start));
SET @year_first = IF(MONTH(@term_start) >= 8, YEAR(@term_start), YEAR(@term_start) - 1);
SET @year_name = CONCAT(@year_first, '-', @year_first + 1);
INSERT INTO academic_years (name, start_date, end_date)
  SELECT @year_name, DATE_ADD('2026-09-01', INTERVAL @shift DAY), DATE_ADD('2027-06-30', INTERVAL @shift DAY) FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM academic_years WHERE name = @year_name);
INSERT INTO semesters (academic_year_id, name, start_date, end_date)
  SELECT (SELECT id FROM academic_years WHERE name = @year_name ORDER BY id LIMIT 1), @sem_name, DATE_ADD('2026-09-01', INTERVAL @shift DAY), DATE_ADD('2027-01-15', INTERVAL @shift DAY) FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM semesters WHERE name = @sem_name);
-- A semester of that name that was already there keeps its dates: the sample data is dated by its start instead.
SET @shift = 7 * ROUND(DATEDIFF(COALESCE((SELECT start_date FROM semesters WHERE name = @sem_name ORDER BY id LIMIT 1),
                                         '2026-09-01'), '2026-09-01') / 7);
INSERT INTO departments (name, code)
  SELECT 'Computer Engineering', 'CE' FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM departments WHERE code = 'CE');
INSERT INTO specializations (department_id, name, code)
  SELECT (SELECT id FROM departments WHERE code = 'CE'), 'Software Engineering', 'SE' FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM specializations WHERE code = 'SE');
INSERT INTO buildings (name, address)
  SELECT 'Main Building', 'University Campus' FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM classrooms WHERE room_number = '101');
INSERT INTO classrooms (building_id, room_number, capacity, room_type)
  SELECT (SELECT id FROM buildings WHERE name = 'Main Building' ORDER BY id LIMIT 1), '101', 30, 'LECTURE' FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM classrooms WHERE room_number = '101');

INSERT INTO users (first_name, last_name, email, password_hash, role, is_active)
  SELECT 'Nigar', 'Huseynova', 'nigar.huseynova@university.edu', @hash, 'TEACHER', 1 FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM users WHERE email = 'nigar.huseynova@university.edu');
INSERT INTO teachers (user_id, department_id, specialization_id, academic_title, office_number)
  SELECT u.id, (SELECT id FROM departments WHERE code = 'CE'), (SELECT id FROM specializations WHERE code = 'SE'),
         'Assistant Professor', 'B-204'
  FROM users u WHERE u.email = 'nigar.huseynova@university.edu'
    AND NOT EXISTS (SELECT 1 FROM teachers t WHERE t.user_id = u.id);

INSERT INTO users (first_name, last_name, email, password_hash, role, university_number, is_active)
  SELECT 'Ali', 'Valiyev', 'ali.valiyev@university.edu', @hash, 'STUDENT', '2026-0001', 1 FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM users WHERE email = 'ali.valiyev@university.edu');
INSERT INTO students (user_id, specialization_id, admission_year, year_level, status)
  SELECT u.id, (SELECT id FROM specializations WHERE code = 'SE'), 2026, 1, 'ACTIVE'
  FROM users u WHERE u.email = 'ali.valiyev@university.edu'
    AND NOT EXISTS (SELECT 1 FROM students s WHERE s.user_id = u.id);

INSERT INTO courses (department_id, course_code, course_name, description, credits)
  SELECT (SELECT id FROM departments WHERE code = 'CE'), 'CS101', 'Intro to Programming', 'Basics of programming', 3 FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM courses WHERE course_code = 'CS101');
INSERT INTO course_sections (course_id, semester_id, section_code, capacity, status)
  SELECT c.id, (SELECT id FROM semesters WHERE name = @sem_name ORDER BY id LIMIT 1), 'A', 30, 'ACTIVE'
  FROM courses c WHERE c.course_code = 'CS101'
    AND NOT EXISTS (SELECT 1 FROM course_sections cs WHERE cs.course_id = c.id);
INSERT INTO teacher_course_sections (teacher_id, course_section_id, role)
  SELECT t.id, cs.id, 'PRIMARY'
  FROM teachers t JOIN users u ON u.id = t.user_id
  JOIN courses c ON c.course_code = 'CS101' JOIN course_sections cs ON cs.course_id = c.id AND cs.section_code = 'A'
  WHERE u.email = 'nigar.huseynova@university.edu'
    AND NOT EXISTS (SELECT 1 FROM teacher_course_sections x WHERE x.course_section_id = cs.id);
INSERT INTO enrollments (student_id, course_section_id, enrollment_date, status)
  SELECT s.id, cs.id, DATE_ADD('2026-09-01', INTERVAL @shift DAY), 'ACTIVE'
  FROM students s JOIN users u ON u.id = s.user_id
  JOIN courses c ON c.course_code = 'CS101' JOIN course_sections cs ON cs.course_id = c.id AND cs.section_code = 'A'
  WHERE u.email = 'ali.valiyev@university.edu'
    AND NOT EXISTS (SELECT 1 FROM enrollments e WHERE e.student_id = s.id AND e.course_section_id = cs.id);
INSERT INTO class_schedules (course_section_id, classroom_id, day_of_week, start_time, end_time)
  SELECT cs.id, (SELECT id FROM classrooms WHERE room_number = '101' ORDER BY id LIMIT 1), 'MONDAY', '09:00:00', '10:30:00'
  FROM courses c JOIN course_sections cs ON cs.course_id = c.id AND cs.section_code = 'A'
  WHERE c.course_code = 'CS101'
    AND NOT EXISTS (SELECT 1 FROM class_schedules x WHERE x.course_section_id = cs.id);
