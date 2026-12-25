-- A Computer Science program with the four-year study plan Khazar University publishes for it (128 credits, December
-- 2023), and a second-year student, Nihad Quliyev, who is halfway through: one failed course to take again, a D, and
-- next semester's courses open for enrollment. Run by SampleDataLoader after extras.sql, at every start while
-- app.sample-data.password is set; what is already there is left as it is. @hash is set by the loader.
SET @current = (SELECT cs.semester_id FROM course_sections cs JOIN courses c ON c.id = cs.course_id
                WHERE c.description LIKE 'Sample data%' ORDER BY cs.id LIMIT 1);
SET @current_start = (SELECT start_date FROM semesters WHERE id = @current);
SET @next = (SELECT id FROM semesters WHERE start_date > @current_start ORDER BY start_date, id LIMIT 1);

INSERT INTO departments (name, code)
  SELECT 'Languages and Humanities', 'HUM' FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM departments WHERE code = 'HUM');
INSERT INTO specializations (department_id, name, code)
  SELECT (SELECT id FROM departments WHERE code = 'CE'), 'Computer Science', 'CS' FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM specializations WHERE code = 'CS');
SET @cs = (SELECT id FROM specializations WHERE code = 'CS');

INSERT INTO courses (department_id, course_code, course_name, description, credits)
  SELECT d.id, v.code, v.name, 'Sample data: Computer Science plan', v.credits
  FROM (VALUES
    ROW('CMS 115', 'Computer Application in Engineering', 3, 'CE'),
    ROW('CMS 140', 'Fundamentals of Computer Programming', 3, 'CE'),
    ROW('CMS 205', 'Object Oriented Programming', 3, 'CE'),
    ROW('CMS 215', 'Data Structures', 3, 'CE'),
    ROW('CMS 220', 'Web & Mobile Programming 1', 3, 'CE'),
    ROW('CMS 241', 'Computer Organization and System Programming', 3, 'CE'),
    ROW('CMS 250', 'Web Programming 2', 3, 'CE'),
    ROW('CMS 309', 'Computer Networks', 3, 'CE'),
    ROW('CMS 316', 'Database Management Systems', 4, 'CE'),
    ROW('CMS 336', 'Design and Analysis of Modern Algorithms', 3, 'CE'),
    ROW('CMS 355', 'Computer Science Lab Project', 3, 'CE'),
    ROW('CMS 362', 'Operating Systems', 3, 'CE'),
    ROW('CMS 395', 'Summer Practice', 6, 'CE'),
    ROW('CMS 401', 'Introduction to Robotics', 4, 'CE'),
    ROW('CMS 410', 'Cisco Certificate Network Administrator 1', 3, 'CE'),
    ROW('CMS 415', 'Artificial Intelligence', 3, 'CE'),
    ROW('CMS 425', 'Soft Computing', 3, 'CE'),
    ROW('CMS 430', 'Software Engineering', 3, 'CE'),
    ROW('CMS 445', 'Machine Learning', 3, 'CE'),
    ROW('CMS 451', 'Information Security', 3, 'CE'),
    ROW('CMS 458', 'Parallel and Distributed Computing', 3, 'CE'),
    ROW('CMS 510', 'Neural Networks', 3, 'CE'),
    ROW('EENG 302', 'Signals and Systems', 3, 'CE'),
    ROW('ETR 346', 'Telecommunication Networks', 3, 'CE'),
    ROW('MATH 101', 'Calculus 1', 3, 'MATH'),
    ROW('MATH 105', 'Calculus 2', 3, 'MATH'),
    ROW('MATH 208', 'Analytic Geometry', 3, 'MATH'),
    ROW('MATH 217', 'Probability Theory and Mathematical Statistics', 3, 'MATH'),
    ROW('MATH 231', 'Applied Linear Algebra and Analysis', 3, 'MATH'),
    ROW('MATH 310', 'Applied Differential Equations', 3, 'MATH'),
    ROW('MATH 312', 'Introduction to Discrete Mathematics', 3, 'MATH'),
    ROW('MATH 317', 'Complex Analysis', 3, 'MATH'),
    ROW('MATH 320', 'Numerical Analysis', 3, 'MATH'),
    ROW('PHSC 150', 'Physics for Computer Science', 3, 'PHYS'),
    ROW('ECON 101', 'Introduction to Economics', 3, 'BUS'),
    ROW('MGT 310', 'Management and Organization', 3, 'BUS'),
    ROW('AZLL 101', 'Azerbaijan Language', 3, 'HUM'),
    ROW('AZC 202', 'Azerbaijan Culture', 2, 'HUM'),
    ROW('AZH 150', 'Azerbaijan History', 3, 'HUM'),
    ROW('ENGL 101', 'English Foundations 1', 4, 'HUM'),
    ROW('ENGL 102', 'English Foundations 2', 4, 'HUM'),
    ROW('ENGL 216', 'ESP Computer Science', 3, 'HUM'),
    ROW('FNLG 201', 'Foreign Language 1', 3, 'HUM'),
    ROW('FNLG 202', 'Foreign Language 2', 3, 'HUM'),
    ROW('HIST 110', 'History of World Civilizations', 3, 'HUM'),
    ROW('PHIL 110', 'Introduction to Philosophy', 3, 'HUM'),
    ROW('LAW 102', 'Law Enforcement Systems', 3, 'HUM'),
    ROW('LAW 220', 'Family Law', 3, 'HUM'),
    ROW('MED 315', 'Life Sciences', 3, 'HUM')) AS v (code, name, credits, dept)
  JOIN departments d ON d.code = v.dept
  WHERE NOT EXISTS (SELECT 1 FROM courses x WHERE x.course_code = v.code);

-- The plan, only while the program has none: later changes to it stay.
SET @new_plan = (SELECT COUNT(*) = 0 FROM study_plan_items WHERE specialization_id = @cs);
INSERT INTO elective_lists (specialization_id, name)
  SELECT @cs, v.name FROM (VALUES ROW('Humanity'), ROW('Social Sciences'), ROW('Major electives')) AS v (name)
  WHERE @new_plan AND NOT EXISTS (SELECT 1 FROM elective_lists x WHERE x.specialization_id = @cs AND x.name = v.name);
INSERT IGNORE INTO elective_list_courses (elective_list_id, course_id)
  SELECT l.id, c.id
  FROM (VALUES
    ROW('Humanity', 'FNLG 201'),
    ROW('Humanity', 'FNLG 202'),
    ROW('Humanity', 'HIST 110'),
    ROW('Humanity', 'PHIL 110'),
    ROW('Humanity', 'LAW 220'),
    ROW('Humanity', 'LAW 102'),
    ROW('Social Sciences', 'MGT 310'),
    ROW('Social Sciences', 'LAW 220'),
    ROW('Social Sciences', 'ECON 101'),
    ROW('Social Sciences', 'LAW 102'),
    ROW('Major electives', 'EENG 302'),
    ROW('Major electives', 'ETR 346'),
    ROW('Major electives', 'CMS 355'),
    ROW('Major electives', 'CMS 430'),
    ROW('Major electives', 'CMS 410'),
    ROW('Major electives', 'CMS 445'),
    ROW('Major electives', 'CMS 425'),
    ROW('Major electives', 'CMS 510'),
    ROW('Major electives', 'CMS 401')) AS v (list, code)
  JOIN elective_lists l ON l.name = v.list AND l.specialization_id = @cs
  JOIN courses c ON c.course_code = v.code
  WHERE @new_plan;
INSERT INTO study_plan_items (specialization_id, study_year, season, course_id, elective_list_id, credits)
  SELECT @cs, v.study_year, v.season, c.id, l.id, IF(l.id IS NULL, NULL, 3)
  FROM (VALUES
    ROW(1, 1, 'FALL', 'AZLL 101', NULL),
    ROW(2, 1, 'FALL', 'AZC 202', NULL),
    ROW(3, 1, 'FALL', 'CMS 115', NULL),
    ROW(4, 1, 'FALL', 'ENGL 101', NULL),
    ROW(5, 1, 'FALL', 'MATH 101', NULL),
    ROW(6, 1, 'FALL', NULL, 'Social Sciences'),
    ROW(7, 1, 'SPRING', 'MATH 105', NULL),
    ROW(8, 1, 'SPRING', 'PHSC 150', NULL),
    ROW(9, 1, 'SPRING', 'ENGL 102', NULL),
    ROW(10, 1, 'SPRING', 'CMS 140', NULL),
    ROW(11, 1, 'SPRING', 'AZH 150', NULL),
    ROW(12, 2, 'FALL', 'MATH 231', NULL),
    ROW(13, 2, 'FALL', 'CMS 205', NULL),
    ROW(14, 2, 'FALL', 'CMS 220', NULL),
    ROW(15, 2, 'FALL', 'ENGL 216', NULL),
    ROW(16, 2, 'FALL', NULL, 'Humanity'),
    ROW(17, 2, 'SPRING', 'CMS 241', NULL),
    ROW(18, 2, 'SPRING', 'CMS 250', NULL),
    ROW(19, 2, 'SPRING', 'MATH 208', NULL),
    ROW(20, 2, 'SPRING', 'CMS 215', NULL),
    ROW(21, 2, 'SPRING', NULL, 'Humanity'),
    ROW(22, 3, 'FALL', 'MATH 310', NULL),
    ROW(23, 3, 'FALL', 'MATH 217', NULL),
    ROW(24, 3, 'FALL', 'CMS 309', NULL),
    ROW(25, 3, 'FALL', 'CMS 336', NULL),
    ROW(26, 3, 'FALL', 'CMS 362', NULL),
    ROW(27, 3, 'FALL', 'CMS 316', NULL),
    ROW(28, 3, 'SPRING', 'MATH 312', NULL),
    ROW(29, 3, 'SPRING', 'MATH 317', NULL),
    ROW(30, 3, 'SPRING', 'MATH 320', NULL),
    ROW(31, 3, 'SPRING', NULL, 'Major electives'),
    ROW(32, 3, 'SPRING', NULL, 'Social Sciences'),
    ROW(33, 3, 'SUMMER', 'CMS 395', NULL),
    ROW(34, 4, 'FALL', 'CMS 415', NULL),
    ROW(35, 4, 'FALL', 'MED 315', NULL),
    ROW(36, 4, 'FALL', 'CMS 451', NULL),
    ROW(37, 4, 'FALL', NULL, 'Major electives'),
    ROW(38, 4, 'SPRING', 'CMS 445', NULL),
    ROW(39, 4, 'SPRING', 'CMS 458', NULL),
    ROW(40, 4, 'SPRING', NULL, 'Major electives'),
    ROW(41, 4, 'SPRING', NULL, 'Major electives')) AS v (pos, study_year, season, code, list)
  LEFT JOIN courses c ON c.course_code = v.code
  LEFT JOIN elective_lists l ON l.name = v.list AND l.specialization_id = @cs
  WHERE @new_plan
  ORDER BY v.pos;

-- The student and what he took: everything below only when his account is new.
SET @new_student = (SELECT COUNT(*) = 0 FROM users WHERE email = 'nihad.quliyev@sample.university.edu');
SET @first_year = YEAR(@current_start) - IF(MONTH(@current_start) >= 8, 0, 1) - 1;
INSERT INTO users (first_name, last_name, email, password_hash, role, university_number, is_active)
  SELECT 'Nihad', 'Quliyev', 'nihad.quliyev@sample.university.edu', @hash, 'STUDENT', '9900061', 1 FROM DUAL WHERE @new_student;
INSERT INTO students (user_id, specialization_id, admission_year, year_level, status)
  SELECT id, @cs, @first_year, 2, 'ACTIVE' FROM users WHERE @new_student AND email = 'nihad.quliyev@sample.university.edu';
SET @nihad = (SELECT s.id FROM students s JOIN users u ON u.id = s.user_id WHERE u.email = 'nihad.quliyev@sample.university.edu');
INSERT INTO users (first_name, last_name, email, password_hash, role, is_active)
  SELECT 'Sevinj', 'Rustamova', 'sevinj.rustamova@sample.university.edu', @hash, 'TEACHER', 1 FROM DUAL
  WHERE @new_student AND NOT EXISTS (SELECT 1 FROM users WHERE email = 'sevinj.rustamova@sample.university.edu');
INSERT INTO teachers (user_id, department_id, specialization_id, academic_title, office_number)
  SELECT u.id, (SELECT id FROM departments WHERE code = 'CE'), @cs, 'Lecturer', 'B-210' FROM users u
  WHERE @new_student AND u.email = 'sevinj.rustamova@sample.university.edu'
    AND NOT EXISTS (SELECT 1 FROM teachers t WHERE t.user_id = u.id);
SET @sevinj = (SELECT t.id FROM teachers t JOIN users u ON u.id = t.user_id WHERE u.email = 'sevinj.rustamova@sample.university.edu');
INSERT INTO classrooms (building_id, room_number, capacity, room_type)
  SELECT (SELECT id FROM buildings WHERE name = 'Main Building' ORDER BY id LIMIT 1), 'CS-1', 30, 'LECTURE' FROM DUAL
  WHERE @new_student AND NOT EXISTS (SELECT 1 FROM classrooms WHERE room_number = 'CS-1');
SET @room = (SELECT id FROM classrooms WHERE room_number = 'CS-1' ORDER BY id LIMIT 1);

-- Last year's two semesters: 52 and 30 weeks before the current one.
SET @start1 = DATE_SUB(@current_start, INTERVAL 364 DAY);
SET @start2 = DATE_SUB(@current_start, INTERVAL 210 DAY);
SET @last_year = CONCAT(@first_year, '-', @first_year + 1);
SET @name1 = CONCAT(CASE WHEN MONTH(@start1) >= 8 THEN 'Fall' WHEN MONTH(@start1) >= 6 THEN 'Summer' ELSE 'Spring' END, ' ', YEAR(@start1));
SET @name2 = CONCAT(CASE WHEN MONTH(@start2) >= 8 THEN 'Fall' WHEN MONTH(@start2) >= 6 THEN 'Summer' ELSE 'Spring' END, ' ', YEAR(@start2));
INSERT INTO academic_years (name, start_date, end_date)
  SELECT @last_year, @start1, DATE_ADD(@start2, INTERVAL 150 DAY) FROM DUAL
  WHERE @new_student AND NOT EXISTS (SELECT 1 FROM academic_years WHERE name = @last_year);
SET @year_id = (SELECT id FROM academic_years WHERE name = @last_year ORDER BY id LIMIT 1);
INSERT INTO semesters (academic_year_id, name, start_date, end_date)
  SELECT @year_id, @name1, @start1, DATE_ADD(@start1, INTERVAL 130 DAY) FROM DUAL
  WHERE @new_student AND NOT EXISTS (SELECT 1 FROM semesters WHERE name = @name1);
INSERT INTO semesters (academic_year_id, name, start_date, end_date)
  SELECT @year_id, @name2, @start2, DATE_ADD(@start2, INTERVAL 130 DAY) FROM DUAL
  WHERE @new_student AND NOT EXISTS (SELECT 1 FROM semesters WHERE name = @name2);
SET @first_term = (SELECT id FROM semesters WHERE name = @name1 ORDER BY id LIMIT 1);
SET @second_term = (SELECT id FROM semesters WHERE name = @name2 ORDER BY id LIMIT 1);

-- Last year's sections are closed with their grades submitted; this semester's and next semester's are open.
CREATE TEMPORARY TABLE sample_cs_sections AS
  SELECT c.id AS course_id, CASE v.term WHEN 'FIRST' THEN @first_term WHEN 'SECOND' THEN @second_term WHEN 'NOW' THEN @current ELSE @next END AS semester_id, v.term, v.grade, v.letter, v.day, v.starts, v.ends
  FROM (VALUES
    ROW('AZLL 101', 'FIRST', 88, 'B', NULL, NULL, NULL),
    ROW('AZC 202', 'FIRST', 93, 'A', NULL, NULL, NULL),
    ROW('CMS 115', 'FIRST', 91, 'A', NULL, NULL, NULL),
    ROW('ENGL 101', 'FIRST', 84, 'B', NULL, NULL, NULL),
    ROW('MATH 101', 'FIRST', 72, 'C', NULL, NULL, NULL),
    ROW('ECON 101', 'FIRST', 86, 'B', NULL, NULL, NULL),
    ROW('MATH 105', 'SECOND', 48, 'F', NULL, NULL, NULL),
    ROW('PHSC 150', 'SECOND', 65, 'D', NULL, NULL, NULL),
    ROW('ENGL 102', 'SECOND', 87, 'B', NULL, NULL, NULL),
    ROW('CMS 140', 'SECOND', 95, 'A', NULL, NULL, NULL),
    ROW('AZH 150', 'SECOND', 90, 'A', NULL, NULL, NULL),
    ROW('MATH 231', 'NOW', NULL, NULL, 'MONDAY', '09:00:00', '10:30:00'),
    ROW('CMS 205', 'NOW', NULL, NULL, 'TUESDAY', '09:00:00', '10:30:00'),
    ROW('CMS 220', 'NOW', NULL, NULL, 'WEDNESDAY', '09:00:00', '10:30:00'),
    ROW('ENGL 216', 'NOW', NULL, NULL, 'THURSDAY', '09:00:00', '10:30:00'),
    ROW('PHIL 110', 'NOW', NULL, NULL, 'FRIDAY', '09:00:00', '10:30:00'),
    ROW('CMS 241', 'NEXT', NULL, NULL, 'MONDAY', '09:00:00', '10:30:00'),
    ROW('CMS 250', 'NEXT', NULL, NULL, 'TUESDAY', '09:00:00', '10:30:00'),
    ROW('MATH 208', 'NEXT', NULL, NULL, 'WEDNESDAY', '09:00:00', '10:30:00'),
    ROW('CMS 215', 'NEXT', NULL, NULL, 'THURSDAY', '09:00:00', '10:30:00'),
    ROW('MATH 105', 'NEXT', NULL, NULL, 'FRIDAY', '09:00:00', '10:30:00'),
    ROW('PHSC 150', 'NEXT', NULL, NULL, 'MONDAY', '10:45:00', '12:15:00'),
    ROW('HIST 110', 'NEXT', NULL, NULL, 'TUESDAY', '10:45:00', '12:15:00'),
    ROW('LAW 220', 'NEXT', NULL, NULL, 'WEDNESDAY', '10:45:00', '12:15:00'),
    ROW('ENGL 102', 'NEXT', NULL, NULL, 'THURSDAY', '10:45:00', '12:15:00'),
    ROW('MATH 310', 'NEXT', NULL, NULL, 'FRIDAY', '10:45:00', '12:15:00')) AS v (code, term, grade, letter, day, starts, ends)
  JOIN courses c ON c.course_code = v.code
  WHERE @new_student;
INSERT INTO course_sections (course_id, semester_id, section_code, capacity, status, grades_submitted_at)
  SELECT p.course_id, p.semester_id, 'K', 30, IF(p.grade IS NULL, 'ACTIVE', 'CLOSED'),
         IF(p.grade IS NULL, NULL, TIMESTAMP(s.end_date, '12:00:00'))
  FROM sample_cs_sections p JOIN semesters s ON s.id = p.semester_id;
INSERT INTO teacher_course_sections (teacher_id, course_section_id, role)
  SELECT @sevinj, cs.id, 'PRIMARY' FROM sample_cs_sections p
  JOIN course_sections cs ON cs.course_id = p.course_id AND cs.semester_id = p.semester_id AND cs.section_code = 'K';
INSERT INTO class_schedules (course_section_id, classroom_id, day_of_week, start_time, end_time)
  SELECT cs.id, @room, p.day, p.starts, p.ends FROM sample_cs_sections p
  JOIN course_sections cs ON cs.course_id = p.course_id AND cs.semester_id = p.semester_id AND cs.section_code = 'K'
  WHERE p.day IS NOT NULL;
INSERT INTO enrollments (student_id, course_section_id, enrollment_date, status, final_grade, letter_grade)
  SELECT @nihad, cs.id, s.start_date, 'ACTIVE', p.grade, p.letter FROM sample_cs_sections p
  JOIN semesters s ON s.id = p.semester_id
  JOIN course_sections cs ON cs.course_id = p.course_id AND cs.semester_id = p.semester_id AND cs.section_code = 'K'
  WHERE p.term <> 'NEXT';
UPDATE students SET current_gpa = (
  SELECT ROUND(SUM(c.credits * CASE p.letter WHEN 'A' THEN 4 WHEN 'B' THEN 3 WHEN 'C' THEN 2 WHEN 'D' THEN 1 ELSE 0 END) / SUM(c.credits), 2)
  FROM sample_cs_sections p JOIN courses c ON c.id = p.course_id WHERE p.grade IS NOT NULL)
  WHERE @new_student AND id = @nihad;
DROP TEMPORARY TABLE sample_cs_sections;

-- What to pass first. Examples made for this sample, not Khazar University's own rules.
INSERT IGNORE INTO course_prerequisites (course_id, prerequisite_id)
  SELECT c.id, p.id FROM (VALUES
    ROW('MATH 105', 'MATH 101'),
    ROW('ENGL 102', 'ENGL 101'),
    ROW('ENGL 216', 'ENGL 102'),
    ROW('FNLG 202', 'FNLG 201'),
    ROW('CMS 205', 'CMS 140'),
    ROW('CMS 220', 'CMS 140'),
    ROW('CMS 241', 'CMS 140'),
    ROW('CMS 250', 'CMS 220'),
    ROW('CMS 215', 'CMS 205'),
    ROW('MATH 208', 'MATH 101'),
    ROW('MATH 310', 'MATH 105'),
    ROW('MATH 217', 'MATH 105'),
    ROW('MATH 317', 'MATH 105'),
    ROW('MATH 320', 'MATH 105'),
    ROW('CMS 309', 'CMS 241'),
    ROW('CMS 362', 'CMS 241'),
    ROW('CMS 336', 'CMS 215'),
    ROW('CMS 316', 'CMS 215'),
    ROW('CMS 415', 'CMS 336'),
    ROW('CMS 415', 'MATH 217'),
    ROW('CMS 445', 'MATH 217'),
    ROW('CMS 445', 'MATH 231'),
    ROW('CMS 451', 'CMS 309'),
    ROW('CMS 458', 'CMS 362')) AS v (code, needs)
  JOIN courses c ON c.course_code = v.code
  JOIN courses p ON p.course_code = v.needs;
