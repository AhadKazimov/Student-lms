package com.educationalproject.studentlms.config;

import org.junit.jupiter.api.Test;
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

        loader.load(PASSWORD);

        assertThat(loader.isLoaded()).isTrue();
        assertThat(count("SELECT COUNT(*) FROM users WHERE email LIKE '%@sample.university.edu'")).isEqualTo(64);
        assertThat(count("SELECT COUNT(*) FROM course_sections cs JOIN courses c ON c.id = cs.course_id "
                + "WHERE c.description LIKE 'Sample data%'")).isEqualTo(10);
        assertThat(count("SELECT COUNT(*) FROM semesters WHERE name = 'Fall 2026'")).isEqualTo(1);
        // The base rows: Nigar teaches CS101-A and CS102-A; Ali is in CS101-A and in sample sections
        assertThat(count("SELECT COUNT(*) FROM teacher_course_sections tcs JOIN teachers t ON t.id = tcs.teacher_id "
                + "JOIN users u ON u.id = t.user_id WHERE u.email = 'nigar.huseynova@university.edu'")).isGreaterThanOrEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM enrollments e JOIN students s ON s.id = e.student_id "
                + "JOIN users u ON u.id = s.user_id WHERE u.email = 'ali.valiyev@university.edu'")).isGreaterThanOrEqualTo(3);
        // Nothing over capacity
        assertThat(count("SELECT COUNT(*) FROM course_sections cs WHERE cs.capacity < (SELECT COUNT(*) FROM enrollments e "
                + "WHERE e.course_section_id = cs.id AND e.status = 'ACTIVE')")).isZero();

        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE email = 'leyla.mammadova@sample.university.edu'",
                String.class);
        assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
        assertThat(passwordEncoder.matches("something else", hash)).isFalse();
    }

    @Test
    void refusesAShortPasswordBeforeWritingAnything() {
        long users = count("SELECT COUNT(*) FROM users");

        assertThatThrownBy(() -> loader.load("short")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 8 characters");
        assertThat(count("SELECT COUNT(*) FROM users")).isEqualTo(users);
    }
}
