package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.entity.WaitlistEntry;
import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.Notifications;
import com.educationalproject.studentlms.repository.ClassScheduleRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.repository.WaitlistRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

/**
 * Waiting lists for full sections. A student joins the queue of a full, open section they could otherwise enroll
 * in. Whenever a seat opens (a drop, or more capacity), the first in line who still fits is enrolled at once, in
 * the same transaction, and emailed; anyone who no longer fits (another section of the course, a time clash, the credit limit, a
 * deactivated account) is taken off the queue, and told why. First come, first served.
 */
@Service
public class WaitlistService {

    private static final Logger log = LoggerFactory.getLogger(WaitlistService.class);

    /** A student's place in a queue: 1 is next. */
    public record Place(Integer courseSectionId, long position, long waiting) {
    }

    /** A queue the student is in, for their dashboard. */
    public record MyWaitlist(Integer courseSectionId, String courseCode, String courseName, String sectionCode,
                             String semester, long position, long waiting) {
    }

    /** A queue as an admin sees it. */
    public record Waiting(long position, Integer studentId, String name, String universityNumber, String email,
                          LocalDateTime joinedAt) {
    }

    private final WaitlistRepository waitlist;
    private final CourseSectionRepository sections;
    private final EnrollmentRepository enrollments;
    private final ClassScheduleRepository schedules;
    private final UserRepository users;
    private final StudentRepository students;
    private final AuditService audit;
    private final Notifications notifications;
    private final DropDeadline dropDeadline;
    private final Clock clock;

    public WaitlistService(WaitlistRepository waitlist, CourseSectionRepository sections, EnrollmentRepository enrollments,
                           ClassScheduleRepository schedules, UserRepository users, StudentRepository students,
                           AuditService audit, Notifications notifications, DropDeadline dropDeadline, Clock clock) {
        this.waitlist = waitlist;
        this.sections = sections;
        this.enrollments = enrollments;
        this.schedules = schedules;
        this.users = users;
        this.students = students;
        this.audit = audit;
        this.notifications = notifications;
        this.dropDeadline = dropDeadline;
        this.clock = clock;
    }

    // ---------- the student ----------

    @Transactional
    public Place join(String email, Integer courseSectionId) {
        Student student = student(email);
        if (courseSectionId == null) {
            throw new IllegalArgumentException("courseSectionId is required");
        }
        CourseSection section = sections.findByIdForUpdate(courseSectionId)
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + courseSectionId));
        if (!"ACTIVE".equalsIgnoreCase(section.getStatus())) {
            throw new IllegalStateException("This course section is not open for enrollment");
        }
        section.requireGradesOpen();
        enrollments.findByStudentIdAndCourseSectionId(student.getId(), section.getId()).ifPresent(e -> {
            throw new IllegalStateException("ACTIVE".equals(e.getStatus()) ? "Already enrolled in this course section"
                    : "You were enrolled in this section before; ask an admin to reinstate you");
        });
        if (waitlist.existsByStudentIdAndCourseSectionId(student.getId(), section.getId())) {
            throw new IllegalStateException("Already on the waitlist for this section");
        }
        if (freeSeats(section) > 0) {
            throw new IllegalStateException("This section has free seats: enroll instead");
        }
        students.findByIdForUpdate(student.getId());
        EnrollmentRules.requireActive(students, student);
        EnrollmentRules.requireFits(enrollments, schedules, student, section);
        EnrollmentRules.requireWithinLimits(enrollments, student, section);

        WaitlistEntry entry = new WaitlistEntry();
        entry.setStudent(student);
        entry.setCourseSection(section);
        entry.setCreatedAt(LocalDateTime.now(clock).withNano(0));
        entry = waitlist.save(entry);
        return place(entry);
    }

    @Transactional
    public void leave(String email, Integer courseSectionId) {
        Student student = student(email);
        WaitlistEntry entry = waitlist.findByStudentIdAndCourseSectionId(student.getId(), courseSectionId)
                .orElseThrow(() -> new IllegalArgumentException("You are not on the waitlist for this section"));
        waitlist.delete(entry);
    }

    /** The student's places in the queues they are in. */
    @Transactional(readOnly = true)
    public List<Place> placesOf(Integer studentId) {
        return waitlist.findByStudentId(studentId).stream().map(this::place).toList();
    }

    /** The queues the student is in, with their place in each. */
    @Transactional(readOnly = true)
    public List<MyWaitlist> mine(String email) {
        Student student = student(email);
        return waitlist.findByStudentId(student.getId()).stream()
                .sorted(java.util.Comparator.comparing(WaitlistEntry::getCreatedAt).thenComparing(WaitlistEntry::getId))
                .map(w -> {
                    CourseSection s = w.getCourseSection();
                    Place p = place(w);
                    return new MyWaitlist(s.getId(), s.getCourse().getCourseCode(), s.getCourse().getCourseName(),
                            s.getSectionCode(), s.getSemester().getName(), p.position(), p.waiting());
                }).toList();
    }

    // ---------- admins ----------

    @Transactional(readOnly = true)
    public List<Waiting> queueOf(Integer courseSectionId) {
        List<WaitlistEntry> queue = waitlist.queue(courseSectionId);
        return java.util.stream.IntStream.range(0, queue.size()).mapToObj(i -> {
            WaitlistEntry w = queue.get(i);
            User u = w.getStudent().getUser();
            return new Waiting(i + 1, w.getStudent().getId(), u.getFirstName() + " " + u.getLastName(),
                    u.getUniversityNumber(), u.getEmail(), w.getCreatedAt());
        }).toList();
    }

    @Transactional
    public void remove(Integer courseSectionId, Integer studentId) {
        WaitlistEntry entry = waitlist.findByStudentIdAndCourseSectionId(studentId, courseSectionId)
                .orElseThrow(() -> new IllegalArgumentException("This student is not on the section's waitlist"));
        waitlist.delete(entry);
        audit.record(event("WAITLIST_REMOVED", "section", courseSectionId).section(courseSectionId)
                .student(entry.getStudent()));
    }

    // ---------- seats opening ----------

    /**
     * Fills the section's free seats from its queue, first in line first. Call in the transaction of whatever
     * opened a seat; the section is locked so a student enrolling at the same moment cannot take the same seat.
     * Returns how many were enrolled.
     */
    @Transactional
    public int fillFreeSeats(Integer courseSectionId) {
        CourseSection section = sections.findByIdForUpdate(courseSectionId).orElse(null);
        if (section == null || !"ACTIVE".equalsIgnoreCase(section.getStatus()) || section.gradesLocked()) {
            return 0;
        }
        int enrolled = 0;
        for (WaitlistEntry next : waitlist.queue(courseSectionId)) {
            if (freeSeats(section) <= 0) {
                break;
            }
            Student student = next.getStudent();
            waitlist.delete(next);
            waitlist.flush();
            students.findByIdForUpdate(student.getId());
            if (enrollments.existsByStudentIdAndCourseSectionId(student.getId(), section.getId())) {
                continue;
            }
            User account = student.getUser();
            if (!Boolean.TRUE.equals(account.getIsActive()) || account.getRole() != User.Role.STUDENT) {
                log.info("Waitlist of section {}: student {} taken off, the account is no longer an active student's",
                        section.getId(), student.getId());
                continue;
            }
            try {
                EnrollmentRules.requireActive(students, student);
                EnrollmentRules.requireFits(enrollments, schedules, student, section);
                EnrollmentRules.requireWithinLimits(enrollments, student, section);
            } catch (IllegalStateException noLongerFits) {
                log.info("Waitlist of section {}: student {} skipped and taken off: {}", section.getId(),
                        student.getId(), noLongerFits.getMessage());
                tellLost(student, section, noLongerFits.getMessage());
                continue;
            }
            Enrollment e = new Enrollment();
            e.setStudent(student);
            e.setCourseSection(section);
            e.setEnrollmentDate(LocalDate.now(clock));
            e.setStatus("ACTIVE");
            e = enrollments.save(e);
            enrollments.flush();
            audit.record(event("ENROLLED_FROM_WAITLIST", "enrollment", e.getId()).section(section.getId())
                    .student(student).after(values("status", "ACTIVE")));
            tell(student, section);
            enrolled++;
        }
        return enrolled;
    }

    /** Takes the student off the section's queue, e.g. once they are in it some other way. */
    @Transactional
    public void forget(Integer studentId, Integer courseSectionId) {
        waitlist.findByStudentIdAndCourseSectionId(studentId, courseSectionId).ifPresent(waitlist::delete);
    }

    private void tell(Student student, CourseSection section) {
        String course = GradeSubmissionService.courseName(section);
        LocalDate lastDay = dropDeadline.lastDay(section.getSemester());
        String text = lastDay != null && !dropDeadline.passed(section.getSemester())
                ? "A seat opened in " + course + " and you were next on the waitlist, so you are now enrolled. "
                        + "If you no longer want it, you can drop it yourself until " + lastDay + "."
                : "A seat opened in " + course + " and you were next on the waitlist, so you are now enrolled. "
                        + "If you no longer want it, ask an admin to take you out.";
        notifications.send(student.getUser(), EmailKind.WAITLIST_ENROLLED, "You are enrolled: " + course, text,
                "/courses/" + section.getId());
    }

    private void tellLost(Student student, CourseSection section, String problem) {
        String course = GradeSubmissionService.courseName(section);
        // Emails never contain a grade, and the rule against repeating a passed course names it.
        String reason = problem.contains("already passed with grade") ? "You have already passed this course" : problem;
        notifications.send(student.getUser(), EmailKind.WAITLIST_LOST, "You lost your waitlist place: " + course,
                "A seat opened in " + course + " and you were next on the waitlist, but you could not be enrolled. Reason:\n\n    "
                        + reason + "\n\nYou are no longer on the waitlist. If this changes, you can enroll or join the waitlist again.",
                "/enroll");
    }

    private long freeSeats(CourseSection section) {
        Integer capacity = section.getCapacity();
        if (capacity == null) {
            return Long.MAX_VALUE;
        }
        return capacity - enrollments.countByCourseSectionIdAndStatus(section.getId(), "ACTIVE");
    }

    private Place place(WaitlistEntry entry) {
        Integer sectionId = entry.getCourseSection().getId();
        long waiting = waitlist.countBySection(List.of(sectionId)).stream().mapToLong(r -> (Long) r[1]).sum();
        return new Place(sectionId, waitlist.positionOf(sectionId, entry.getCreatedAt(), entry.getId()), waiting);
    }

    private Student student(String email) {
        User user = users.findByEmail(email).orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        return students.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));
    }
}
