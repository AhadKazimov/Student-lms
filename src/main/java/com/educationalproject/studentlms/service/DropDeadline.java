package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.Semester;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Until when students may drop a course themselves: the semester's own last day to drop if an admin set one,
 * otherwise app.enrollment.drop-days after the semester starts (14 by default), the last day included. After that
 * only an admin (or registrar) can take them out. A semester with neither has no such deadline. Grades submitted for the section end it too (CourseSection.requireGradesOpen).
 */
@Component
public class DropDeadline {

    private final int days;
    private final Clock clock;

    public DropDeadline(@Value("${app.enrollment.drop-days:14}") int days, Clock clock) {
        if (days < 0) {
            throw new IllegalStateException("app.enrollment.drop-days cannot be negative");
        }
        this.days = days;
        this.clock = clock;
    }

    /** The last day a student may drop a course of this semester; null if there is no deadline. */
    public LocalDate lastDay(Semester semester) {
        if (semester == null) {
            return null;
        }
        if (semester.getDropDeadline() != null) {
            return semester.getDropDeadline();
        }
        return semester.getStartDate() == null ? null : semester.getStartDate().plusDays(days);
    }

    public boolean passed(Semester semester) {
        LocalDate last = lastDay(semester);
        return last != null && LocalDate.now(clock).isAfter(last);
    }
}
