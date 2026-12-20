package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.Notifications;
import com.educationalproject.studentlms.repository.AttendanceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Too many absences in a course: a student is over the limit when, after at least
 * {@code app.attendance.warn-after-classes} marked classes, their absences are at least
 * {@code app.attendance.warn-percent} percent of them. Late and excused do not count as absent.
 * <p>
 * The first time a student goes over, they and the section's teachers get an email (both kinds can be turned
 * off). The enrollment remembers it, so marking more classes sends nothing new; once the share falls below the
 * limit it is forgotten, and going over again warns again.
 */
@Component
public class AttendanceWarning {

    /** Absences and marked classes of one enrollment, and whether that is over the limit. */
    public record Absences(long absent, long marked, boolean over) {
    }

    private final AttendanceRepository attendance;
    private final Notifications notifications;
    private final Clock clock;
    private final int percent;
    private final int afterClasses;

    public AttendanceWarning(AttendanceRepository attendance, Notifications notifications, Clock clock,
                             @Value("${app.attendance.warn-percent:25}") int percent,
                             @Value("${app.attendance.warn-after-classes:4}") int afterClasses) {
        if (percent < 1 || percent > 100) {
            throw new IllegalStateException("app.attendance.warn-percent must be between 1 and 100");
        }
        this.attendance = attendance;
        this.notifications = notifications;
        this.clock = clock;
        this.percent = percent;
        this.afterClasses = Math.max(1, afterClasses);
    }

    public int percent() {
        return percent;
    }

    public boolean over(long absent, long marked) {
        return marked >= afterClasses && absent * 100 >= (long) percent * marked;
    }

    /** Absences per enrollment; an enrollment with no marks has 0 of 0. */
    public Map<Integer, Absences> of(Collection<Integer> enrollmentIds) {
        if (enrollmentIds.isEmpty()) {
            return Map.of();
        }
        return attendance.countAbsences(enrollmentIds).stream().collect(Collectors.toMap(
                r -> (Integer) r[0],
                r -> {
                    long absent = ((Number) r[1]).longValue();
                    long marked = ((Number) r[2]).longValue();
                    return new Absences(absent, marked, over(absent, marked));
                }));
    }

    /** After a mark: warn on first going over, forget once back under. Call in the marking transaction, after saving. */
    public void check(Enrollment e) {
        Absences a = of(List.of(e.getId())).getOrDefault(e.getId(), new Absences(0, 0, false));
        if (!a.over()) {
            e.setAttendanceWarnedAt(null);
            return;
        }
        if (e.getAttendanceWarnedAt() != null) {
            return;
        }
        e.setAttendanceWarnedAt(LocalDateTime.now(clock).withNano(0));
        if (!notifications.on()) {
            return;
        }
        CourseSection section = e.getCourseSection();
        String course = GradeSubmissionService.courseName(section);
        notifications.send(e.getStudent().getUser(), EmailKind.ATTENDANCE_WARNING, "Too many absences: " + course,
                "You were absent from " + a.absent() + " of the " + a.marked() + " classes of " + course
                        + " marked so far. That is at or over the limit of " + percent
                        + "%. Please talk to your teacher about catching up.",
                "/attendance");
        User u = e.getStudent().getUser();
        String student = u.getFirstName() + " " + u.getLastName()
                + (u.getUniversityNumber() == null ? "" : " (" + u.getUniversityNumber() + ")");
        notifications.sendToTeachersOf(section.getId(), EmailKind.STUDENT_ABSENCES, "Too many absences: " + student,
                student + " was absent from " + a.absent() + " of the " + a.marked() + " classes of " + course
                        + " marked so far. That is at or over the limit of " + percent + "%.",
                "/sections/" + section.getId());
    }
}
