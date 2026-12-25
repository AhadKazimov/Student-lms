package com.educationalproject.studentlms.config;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * The sample data loads in full on a database that does not have it (on GitHub the test database starts empty),
 * in the test's transaction, which is rolled back afterwards. Skipped where the sample data is already loaded.
 */
@SpringBootTest
@Transactional
class SampleDataDbTest {

    private static final String PASSWORD = "Sample-Test-4821";

    @Autowired SampleDataLoader loader;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwordEncoder;

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    @Test
    void loadsEverythingWithTheGivenPassword() {
        assumeFalse(loader.isLoaded(), "sample data already in this database");

        // The week the sample data was written for: nothing moves.
        loader.load(PASSWORD, LocalDate.of(2026, 12, 16));

        assertThat(loader.isLoaded()).isTrue();
        // 66 students and teachers, an admin and a registrar
        assertThat(count("SELECT COUNT(*) FROM users WHERE email LIKE '%@sample.university.edu'")).isEqualTo(68);
        assertThat(count("SELECT COUNT(*) FROM users WHERE email = 'rauf.ismayilov@sample.university.edu' AND role = 'ADMIN'")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM users WHERE email = 'sevda.karimli@sample.university.edu' AND role = 'REGISTRAR'")).isEqualTo(1);
        // 10 sections now and 3 open for next semester, with teachers and class times, and 26 of the Computer Science plan
        assertThat(count("SELECT COUNT(*) FROM course_sections cs JOIN courses c ON c.id = cs.course_id "
                + "WHERE c.description LIKE 'Sample data%'")).isEqualTo(39);
        assertThat(jdbc.queryForObject("SELECT start_date FROM semesters WHERE name = 'Fall 2026'", LocalDate.class))
                .isEqualTo(LocalDate.of(2026, 9, 1));
        assertThat(jdbc.queryForObject("SELECT start_date FROM semesters WHERE name = 'Spring 2027'", LocalDate.class))
                .isEqualTo(LocalDate.of(2027, 2, 1));
        assertThat(count("SELECT COUNT(*) FROM course_sections cs JOIN semesters s ON s.id = cs.semester_id "
                + "WHERE s.name = 'Spring 2027' AND cs.status = 'ACTIVE' AND cs.section_code <> 'K' "
                + "AND EXISTS (SELECT 1 FROM teacher_course_sections t WHERE t.course_section_id = cs.id) "
                + "AND EXISTS (SELECT 1 FROM class_schedules x WHERE x.course_section_id = cs.id)")).isEqualTo(3);

        // Adding the later additions again changes nothing.
        loader.addExtras(PASSWORD);
        assertThat(count("SELECT COUNT(*) FROM users WHERE email LIKE '%@sample.university.edu'")).isEqualTo(68);
        assertThat(count("SELECT COUNT(*) FROM course_sections cs JOIN courses c ON c.id = cs.course_id "
                + "WHERE c.description LIKE 'Sample data%'")).isEqualTo(39);
        // The base rows: Nigar teaches CS101-A and CS102-A; Ali is in CS101-A and in sample sections
        assertThat(count("SELECT COUNT(*) FROM teacher_course_sections tcs JOIN teachers t ON t.id = tcs.teacher_id "
                + "JOIN users u ON u.id = t.user_id WHERE u.email = 'nigar.huseynova@university.edu'")).isGreaterThanOrEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM enrollments e JOIN students s ON s.id = e.student_id "
                + "JOIN users u ON u.id = s.user_id WHERE u.email = 'ali.valiyev@university.edu'")).isGreaterThanOrEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM course_prerequisites")).isGreaterThanOrEqualTo(24);
        // The Computer Science plan: 128 credits, and Nihad with two semesters of grades behind him
        assertThat(count("SELECT SUM(COALESCE(i.credits, c.credits)) FROM study_plan_items i "
                + "LEFT JOIN courses c ON c.id = i.course_id JOIN specializations s ON s.id = i.specialization_id "
                + "WHERE s.code = 'CS'")).isEqualTo(128);
        assertThat(count("SELECT COUNT(*) FROM enrollments e JOIN students s ON s.id = e.student_id JOIN users u ON u.id = s.user_id "
                + "WHERE u.email = 'nihad.quliyev@sample.university.edu' AND e.final_grade IS NOT NULL")).isEqualTo(11);
        // Nothing over capacity
        assertThat(count("SELECT COUNT(*) FROM course_sections cs WHERE cs.capacity < (SELECT COUNT(*) FROM enrollments e "
                + "WHERE e.course_section_id = cs.id AND e.status = 'ACTIVE')")).isZero();

        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE email = 'leyla.mammadova@sample.university.edu'",
                String.class);
        assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
        assertThat(passwordEncoder.matches("something else", hash)).isFalse();
    }

    @Test
    void loadedLaterItsDatesMoveByWholeWeeks() {
        assumeFalse(loader.isLoaded(), "sample data already in this database");

        // 39 weeks later: the term starts on 1 June 2027 (still a Tuesday) and is named after it.
        loader.load(PASSWORD, LocalDate.of(2027, 9, 15));

        assertThat(jdbc.queryForObject("SELECT start_date FROM semesters WHERE name = 'Summer 2027'", LocalDate.class))
                .isEqualTo(LocalDate.of(2027, 6, 1));
        assertThat(count("SELECT COUNT(*) FROM academic_years WHERE name = '2026-2027'")).isEqualTo(1);
        // The final exam is still due four weeks after the week of loading.
        assertThat(jdbc.queryForObject("SELECT MAX(a.due_date) FROM assessments a JOIN course_sections cs "
                        + "ON cs.id = a.course_section_id JOIN semesters s ON s.id = cs.semester_id WHERE s.name = 'Summer 2027'",
                LocalDateTime.class)).isEqualTo(LocalDateTime.of(2027, 10, 12, 23, 59));
        // Attendance is still on each class's own weekday.
        assertThat(count("SELECT COUNT(*) FROM attendance a JOIN class_schedules sch ON sch.id = a.schedule_id "
                + "WHERE UPPER(DAYNAME(a.date)) <> sch.day_of_week")).isZero();
        assertThat(count("SELECT COUNT(*) FROM attendance a JOIN enrollments e ON e.id = a.enrollment_id "
                + "JOIN course_sections cs ON cs.id = e.course_section_id JOIN semesters s ON s.id = cs.semester_id "
                + "WHERE s.name = 'Summer 2027'")).isPositive();
    }

    @Test
    void refusesAShortPasswordBeforeWritingAnything() {
        long users = count("SELECT COUNT(*) FROM users");

        assertThatThrownBy(() -> loader.load("short")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 8 characters");
        assertThat(count("SELECT COUNT(*) FROM users")).isEqualTo(users);
    }
}
