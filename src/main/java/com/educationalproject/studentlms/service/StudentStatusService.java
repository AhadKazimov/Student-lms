package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.StudentStatus;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.ExamRetakeRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.WaitlistRepository;
import com.educationalproject.studentlms.util.RequestParsing;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

/**
 * Staff set whether a student is studying, on leave, graduated or withdrawn. Only active students can enroll (see
 * EnrollmentRules.requireActive); the others can still log in and see their grades and transcript.
 */
@Service
public class StudentStatusService {

    private final StudentRepository students;
    private final EnrollmentRepository enrollments;
    private final WaitlistRepository waitlist;
    private final ExamRetakeRepository retakes;
    private final AuditService audit;
    private final Clock clock;

    public StudentStatusService(StudentRepository students, EnrollmentRepository enrollments,
                                WaitlistRepository waitlist, ExamRetakeRepository retakes, AuditService audit,
                                Clock clock) {
        this.retakes = retakes;
        this.students = students;
        this.enrollments = enrollments;
        this.waitlist = waitlist;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Refused while the student is in a section whose grades are not submitted, or an exam retake has no score: somebody has to decide about those
     * courses first. Their places on waitlists are given up. Graduating sets the graduation year.
     */
    // READ COMMITTED: once the student is locked, an enrollment committed meanwhile must be counted.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void change(Integer studentId, String requested) {
        StudentStatus status = RequestParsing.parseEnum(StudentStatus.class, requested, "status");
        Student student = students.findByIdForUpdate(studentId)
                .filter(s -> s.getUser().getRole() == User.Role.STUDENT)
                .orElseThrow(() -> new IllegalArgumentException("Student not found: " + studentId));
        StudentStatus before = StudentStatus.of(student.getStatus());
        if (status == before) {
            return;
        }
        if (status != StudentStatus.ACTIVE) {
            long open = enrollments.countUnfinishedByStudentId(studentId);
            if (open > 0) {
                User u = student.getUser();
                throw new IllegalStateException(u.getFirstName() + " " + u.getLastName() + " is enrolled in "
                        + (open == 1 ? "1 section" : open + " sections")
                        + " whose grades are not submitted yet. Drop them from those sections first,"
                        + " or wait until the grades are submitted.");
            }
            ExamRetakeService.requireNoneWaiting(retakes, student);
            waitlist.deleteAll(waitlist.findByStudentId(studentId));
        }
        student.setStatus(status.name());
        student.setGraduationYear(status == StudentStatus.GRADUATED ? LocalDate.now(clock).getYear() : null);
        students.save(student);
        audit.record(event("STUDENT_STATUS_CHANGED", "student", studentId).student(student)
                .before(values("status", before.name())).after(values("status", status.name())));
    }
}
