package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.Notifications;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.util.RequestParsing;
import com.educationalproject.studentlms.dto.AttendanceRequest;
import com.educationalproject.studentlms.entity.*;
import com.educationalproject.studentlms.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

@Service
public class AttendanceService {

    private final UserRepository userRepository;
    private final TeacherRepository teacherRepository;
    private final ClassScheduleRepository classScheduleRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AttendanceRepository attendanceRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;

    private final AuditService audit;
    private final Notifications notifications;
    private final AttendanceWarning warning;
    private final java.time.Clock clock;

    public AttendanceService(UserRepository userRepository,
                             TeacherRepository teacherRepository,
                             ClassScheduleRepository classScheduleRepository,
                             EnrollmentRepository enrollmentRepository,
                             AttendanceRepository attendanceRepository,
                             TeacherCourseSectionRepository teacherCourseSectionRepository,
                             AuditService audit,
                             Notifications notifications,
                             AttendanceWarning warning,
                             java.time.Clock clock) {
        this.clock = clock;
        this.notifications = notifications;
        this.warning = warning;
        this.audit = audit;
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.classScheduleRepository = classScheduleRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.attendanceRepository = attendanceRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
    }

    @Transactional
    public String markAttendance(String teacherEmail, AttendanceRequest request) {
        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + teacherEmail));
        Teacher teacher = teacherRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No teacher profile for this user"));

        InputValidation.requireValue(request.getScheduleId(), "scheduleId");
        InputValidation.requireValue(request.getStudentId(), "studentId");
        LocalDate date = RequestParsing.parseDate(request.getDate(), "date");
        Attendance.AttendanceStatus status =
                RequestParsing.parseEnum(Attendance.AttendanceStatus.class, request.getStatus(), "status");

        ClassSchedule schedule = classScheduleRepository.findById(request.getScheduleId())
                .orElseThrow(() -> new IllegalArgumentException("Schedule not found: " + request.getScheduleId()));

        Integer sectionId = schedule.getCourseSection().getId();
        boolean teachesThisSection = teacherCourseSectionRepository
                .existsByTeacherIdAndCourseSectionId(teacher.getId(), sectionId);
        if (!teachesThisSection) {
            throw new SecurityException("You do not teach this course section");
        }

        schedule.getCourseSection().requireGradesOpen();
        checkClassDate(schedule, date);
        if (date.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("date " + date + " is in the future: attendance is taken once the day has come");
        }

        Enrollment enrollment = enrollmentRepository.findByStudentIdAndCourseSectionId(request.getStudentId(), sectionId)
                .orElseThrow(() -> new IllegalArgumentException("Student is not enrolled in this course section"));
        if (!"ACTIVE".equalsIgnoreCase(enrollment.getStatus())) {
            throw new IllegalStateException("Only active students can be marked; this enrollment is "
                    + enrollment.getStatus());
        }
        String note = InputValidation.optionalText(request.getNote(), "note", 1000);

        // One mark per student, class and date: marking again corrects the mark.
        Attendance existing = attendanceRepository
                .findByEnrollmentIdAndScheduleIdAndDate(enrollment.getId(), schedule.getId(), date)
                .orElse(null);
        var before = existing == null ? null
                : values("status", existing.getStatus() == null ? null : existing.getStatus().name(), "note", existing.getNote());
        Attendance attendance = existing != null ? existing : new Attendance();
        attendance.setEnrollment(enrollment);
        attendance.setSchedule(schedule);
        attendance.setDate(date);
        attendance.setStatus(status);
        attendance.setNote(note);
        attendanceRepository.save(attendance);
        attendanceRepository.flush();
        warning.check(enrollment);
        boolean wasAbsent = before != null && "ABSENT".equals(before.get("status"));
        if (status == Attendance.AttendanceStatus.ABSENT && !wasAbsent && notifications.on()) {
            var section = schedule.getCourseSection();
            notifications.send(enrollment.getStudent().getUser(), EmailKind.ABSENT,
                    "Marked absent: " + section.getCourse().getCourseCode() + " on " + date,
                    "You were marked absent from " + GradeSubmissionService.courseName(section) + " on " + date + "."
                            + " If this is a mistake, please talk to your teacher.",
                    "/attendance");
        }

        var after = values("status", status.name(), "note", note);
        if (before == null || AuditService.differs(before, after)) {
            var e = event(existing == null ? "ATTENDANCE_MARKED" : "ATTENDANCE_CHANGED", "attendance", attendance.getId())
                    .section(sectionId)
                    .student(enrollment.getStudent())
                    .with("date", date.toString())
                    .with("scheduleId", schedule.getId());
            if (before != null) e.before(before);
            audit.record(e.after(after));
        }

        return (existing != null ? "Attendance changed: " : "Attendance marked: ")
                + status + " for student " + request.getStudentId();
    }

    /** A class can only be marked on its own weekday and inside its semester. */
    static void checkClassDate(ClassSchedule schedule, LocalDate date) {
        if (!date.getDayOfWeek().name().equals(schedule.getDayOfWeek())) {
            throw new IllegalArgumentException("date " + date + " is a " + date.getDayOfWeek()
                    + ", but this class meets on " + schedule.getDayOfWeek());
        }
        Semester semester = schedule.getCourseSection().getSemester();
        if (semester != null && ((semester.getStartDate() != null && date.isBefore(semester.getStartDate()))
                || (semester.getEndDate() != null && date.isAfter(semester.getEndDate())))) {
            throw new IllegalArgumentException("date " + date + " is outside " + semester.getName()
                    + " (" + semester.getStartDate() + " to " + semester.getEndDate() + ")");
        }
    }
}