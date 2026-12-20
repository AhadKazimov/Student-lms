-- Added to the sample data at every start while app.sample-data.password is set, after base.sql and seed.sql. Each
-- row only when it is missing, so a database that loaded the sample data before these were written gets them too.
-- @hash (the sample password) and @today are set by SampleDataLoader.

-- An admin and a registrar, for trying those screens without a real account.
INSERT INTO users (first_name, last_name, email, password_hash, role, is_active)
  SELECT 'Rauf', 'Ismayilov', 'rauf.ismayilov@sample.university.edu', @hash, 'ADMIN', 1 FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM users WHERE email = 'rauf.ismayilov@sample.university.edu');
INSERT INTO users (first_name, last_name, email, password_hash, role, is_active)
  SELECT 'Sevda', 'Karimli', 'sevda.karimli@sample.university.edu', @hash, 'REGISTRAR', 1 FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM users WHERE email = 'sevda.karimli@sample.university.edu');

-- Next semester, open for enrollment: it starts on the first Monday at least two weeks after the sample semester
-- ends, in the same academic year. Students can enroll in it, and drop again until two weeks after it starts.
SET @current = (SELECT cs.semester_id FROM course_sections cs JOIN courses c ON c.id = cs.course_id
                WHERE c.description LIKE 'Sample data%' ORDER BY cs.id LIMIT 1);
SET @after = (SELECT DATE_ADD(end_date, INTERVAL 14 DAY) FROM semesters WHERE id = @current);
SET @next_start = DATE_ADD(@after, INTERVAL MOD(7 - WEEKDAY(@after), 7) DAY);
SET @next_name = CONCAT(CASE WHEN MONTH(@next_start) >= 8 THEN 'Fall' WHEN MONTH(@next_start) >= 6 THEN 'Summer' ELSE 'Spring' END,
                        ' ', YEAR(@next_start));
INSERT INTO semesters (academic_year_id, name, start_date, end_date)
  SELECT academic_year_id, @next_name, @next_start, DATE_ADD(@next_start, INTERVAL 130 DAY) FROM semesters
  WHERE id = @current AND @next_start IS NOT NULL
    AND NOT EXISTS (SELECT 1 FROM semesters WHERE name = @next_name);
SET @next = (SELECT id FROM semesters WHERE name = @next_name ORDER BY id LIMIT 1);

-- Three courses run again next semester, with the same teachers, rooms and times as now.
INSERT INTO course_sections (course_id, semester_id, section_code, capacity, status)
  SELECT now_s.course_id, @next, now_s.section_code, 30, 'ACTIVE'
  FROM course_sections now_s JOIN courses c ON c.id = now_s.course_id
  WHERE now_s.semester_id = @current AND c.description LIKE 'Sample data%'
    AND c.course_code IN ('CS201', 'MATH201', 'PHYS102') AND @next IS NOT NULL
    AND NOT EXISTS (SELECT 1 FROM course_sections x WHERE x.course_id = now_s.course_id AND x.semester_id = @next);
INSERT INTO teacher_course_sections (teacher_id, course_section_id, role)
  SELECT tcs.teacher_id, next_s.id, tcs.role
  FROM course_sections next_s
  JOIN course_sections now_s ON now_s.course_id = next_s.course_id AND now_s.section_code = next_s.section_code
    AND now_s.semester_id = @current
  JOIN teacher_course_sections tcs ON tcs.course_section_id = now_s.id
  JOIN courses c ON c.id = next_s.course_id AND c.description LIKE 'Sample data%'
  WHERE next_s.semester_id = @next
    AND NOT EXISTS (SELECT 1 FROM teacher_course_sections x WHERE x.course_section_id = next_s.id);
INSERT INTO class_schedules (course_section_id, classroom_id, day_of_week, start_time, end_time)
  SELECT next_s.id, sch.classroom_id, sch.day_of_week, sch.start_time, sch.end_time
  FROM course_sections next_s
  JOIN course_sections now_s ON now_s.course_id = next_s.course_id AND now_s.section_code = next_s.section_code
    AND now_s.semester_id = @current
  JOIN class_schedules sch ON sch.course_section_id = now_s.id
  JOIN courses c ON c.id = next_s.course_id AND c.description LIKE 'Sample data%'
  WHERE next_s.semester_id = @next
    AND NOT EXISTS (SELECT 1 FROM class_schedules x WHERE x.course_section_id = next_s.id);
