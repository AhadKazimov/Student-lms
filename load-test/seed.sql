-- Test data for the enrollment load test (scripts/load-test.ps1). Only ever loaded into the scratch database
-- lms_load, which the script creates from the migrations and drops afterwards.
-- 2,000 students and 40 sections of 30 places. Every student's password is LoadTest-Password-1 (a test value
-- for this scratch database only; the hash below is of that).
SET SESSION cte_max_recursion_depth = 5000;

INSERT INTO academic_years (name) VALUES ('Load 2026');
INSERT INTO semesters (academic_year_id, name, start_date, end_date)
VALUES (LAST_INSERT_ID(), 'Load Fall 2026', '2026-09-01', '2027-01-15');
SET @semester = LAST_INSERT_ID();
INSERT INTO departments (name, code) VALUES ('Load Department', 'LOAD');
SET @dept = LAST_INSERT_ID();
INSERT INTO specializations (department_id, name, code) VALUES (@dept, 'Load Specialization', 'LOADSPEC');
SET @spec = LAST_INSERT_ID();

INSERT INTO courses (department_id, course_code, course_name, credits)
WITH RECURSIVE n (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 40)
SELECT @dept, CONCAT('LOAD', LPAD(i, 3, '0')), CONCAT('Load course ', i), 4 FROM n;

INSERT INTO course_sections (course_id, semester_id, section_code, capacity, status)
SELECT id, @semester, 'A', 30, 'ACTIVE' FROM courses WHERE department_id = @dept ORDER BY id;

INSERT INTO users (first_name, last_name, email, password_hash, role, is_active)
WITH RECURSIVE n (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 2000)
SELECT 'Load', CONCAT('Student ', i), CONCAT('load', LPAD(i, 4, '0'), '@load.invalid'),
       '$2a$10$zuz7Auf9rpkfAcirl5xb.e9jvNMMyqnAUDIdqHluY1str4HItwDjC', 'STUDENT', 1
FROM n;

INSERT INTO students (user_id, specialization_id, admission_year, status)
SELECT id, @spec, 2026, 'ACTIVE' FROM users WHERE email LIKE '%@load.invalid' ORDER BY id;
