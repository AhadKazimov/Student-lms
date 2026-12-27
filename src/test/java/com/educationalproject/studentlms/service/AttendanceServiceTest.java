package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.dto.AttendanceRequest;
import com.educationalproject.studentlms.entity.Attendance;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AttendanceRepository;
import com.educationalproject.studentlms.repository.ClassScheduleRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AttendanceServiceTest {

    private static final String EMAIL = "teacher@uni.edu";

    @Mock UserRepository userRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock ClassScheduleRepository classScheduleRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock AttendanceRepository attendanceRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;

    @Mock AuditService audit;
    @Mock com.educationalproject.studentlms.mail.Notifications notifications;
    @Mock AttendanceWarning warning;
    @org.mockito.Spy java.time.Clock clock = java.time.Clock.fixed(
            java.time.Instant.parse("2026-12-18T08:00:00Z"), java.time.ZoneOffset.UTC); // a Friday
    @InjectMocks AttendanceService service;

    private ClassSchedule schedule;
    private Semester semester;
    private Enrollment enrollment;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(1);
        Teacher teacher = new Teacher();
        teacher.setId(100);
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(teacherRepository.findByUserId(1)).thenReturn(Optional.of(teacher));

        semester = new Semester();
        semester.setName("Fall 2026");
        semester.setStartDate(LocalDate.of(2026, 9, 1));
        semester.setEndDate(LocalDate.of(2027, 1, 15));
        CourseSection section = new CourseSection();
        section.setId(5);
        section.setSemester(semester);
        section.setCourse(new com.educationalproject.studentlms.entity.Course());
        schedule = new ClassSchedule();
        schedule.setId(7);
        schedule.setCourseSection(section);
        schedule.setDayOfWeek("FRIDAY"); // 2026-12-11 is a Friday
        enrollment = new Enrollment();
        enrollment.setId(300);
        enrollment.setStatus("ACTIVE");
        enrollment.setStudent(new com.educationalproject.studentlms.entity.Student());
        lenient().when(classScheduleRepository.findById(7)).thenReturn(Optional.of(schedule));
        lenient().when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(true);
        lenient().when(enrollmentRepository.findByStudentIdAndCourseSectionId(20, 5)).thenReturn(Optional.of(enrollment));
    }

    @Test
    void marksAttendance() {
        String result = service.markAttendance(EMAIL, request("2026-12-11", "late", "Bus delay"));

        ArgumentCaptor<Attendance> captor = ArgumentCaptor.forClass(Attendance.class);
        verify(attendanceRepository).save(captor.capture());
        Attendance saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(Attendance.AttendanceStatus.LATE);
        assertThat(saved.getDate()).isEqualTo(LocalDate.of(2026, 12, 11));
        assertThat(saved.getEnrollment()).isSameAs(enrollment);
        assertThat(saved.getSchedule()).isSameAs(schedule);
        assertThat(saved.getNote()).isEqualTo("Bus delay");
        assertThat(result).isEqualTo("Attendance marked: LATE for student 20");
    }

    @Test
    void aClassCanBeMarkedOnItsDayButNotBefore() {
        service.markAttendance(EMAIL, request("2026-12-18", "PRESENT", null));

        assertThatThrownBy(() -> service.markAttendance(EMAIL, request("2026-12-25", "PRESENT", null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("2026-12-25 is in the future");
        verify(attendanceRepository, org.mockito.Mockito.times(1)).save(any());
    }

    @Test
    void unknownStatusIsBadRequest() {
        assertThatThrownBy(() -> service.markAttendance(EMAIL, request("2026-12-11", "sick", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("status must be one of PRESENT, ABSENT, LATE, EXCUSED");
        verify(attendanceRepository, never()).save(any());
    }

    @Test
    void missingStatusIsBadRequestNotACrash() {
        assertThatThrownBy(() -> service.markAttendance(EMAIL, request("2026-12-11", null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("status is required");
    }

    @Test
    void badDateIsBadRequestNotACrash() {
        assertThatThrownBy(() -> service.markAttendance(EMAIL, request("11.12.2026", "PRESENT", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("date must be a date like 2026-12-31");
        verify(attendanceRepository, never()).save(any());
    }

    @Test
    void teacherWhoDoesNotTeachSectionIsForbidden() {
        when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(false);

        assertThatThrownBy(() -> service.markAttendance(EMAIL, request("2026-12-11", "PRESENT", null)))
                .isInstanceOf(SecurityException.class);
        verify(attendanceRepository, never()).save(any());
    }

    @Test
    void studentNotEnrolledIsBadRequest() {
        when(enrollmentRepository.findByStudentIdAndCourseSectionId(20, 5)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markAttendance(EMAIL, request("2026-12-11", "PRESENT", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not enrolled");
    }

    @Test
    void unknownScheduleIsBadRequest() {
        when(classScheduleRepository.findById(7)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markAttendance(EMAIL, request("2026-12-11", "PRESENT", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Schedule not found");
    }

    @Test
    void dateOnAnotherWeekdayIsBadRequest() {
        assertThatThrownBy(() -> service.markAttendance(EMAIL, request("2026-12-08", "present", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("date 2026-12-08 is a TUESDAY, but this class meets on FRIDAY");
        verify(attendanceRepository, never()).save(any());
    }

    @Test
    void dateOutsideSemesterIsBadRequest() {
        assertThatThrownBy(() -> service.markAttendance(EMAIL, request("2027-01-22", "present", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("date 2027-01-22 is outside Fall 2026 (2026-09-01 to 2027-01-15)");
        verify(attendanceRepository, never()).save(any());
    }

    @Test
    void semesterWithoutDatesSkipsRangeCheck() {
        semester.setStartDate(null);
        semester.setEndDate(null);

        service.markAttendance(EMAIL, request("2024-01-05", "present", null)); // a Friday

        verify(attendanceRepository).save(any());
    }

    @Test
    void missingScheduleIdIsBadRequest() {
        AttendanceRequest r = request("2026-12-11", "present", null);
        r.setScheduleId(null);

        assertThatThrownBy(() -> service.markAttendance(EMAIL, r)).hasMessage("scheduleId is required");
    }

    @Test
    void markingAgainCorrectsTheExistingMark() {
        Attendance existing = new Attendance();
        existing.setId(55);
        existing.setStatus(Attendance.AttendanceStatus.ABSENT);
        when(attendanceRepository.findByEnrollmentIdAndScheduleIdAndDate(300, 7, LocalDate.of(2026, 12, 11)))
                .thenReturn(Optional.of(existing));

        String result = service.markAttendance(EMAIL, request("2026-12-11", "present", "came late to register"));

        verify(attendanceRepository).save(existing);
        assertThat(existing.getStatus()).isEqualTo(Attendance.AttendanceStatus.PRESENT);
        assertThat(existing.getNote()).isEqualTo("came late to register");
        assertThat(result).isEqualTo("Attendance changed: PRESENT for student 20");
    }

    @Test
    void droppedStudentCannotBeMarked() {
        enrollment.setStatus("DROPPED");

        assertThatThrownBy(() -> service.markAttendance(EMAIL, request("2026-12-11", "present", null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Only active students can be marked; this enrollment is DROPPED");
        verify(attendanceRepository, never()).save(any());
    }

    @Test
    void blankNoteIsStoredAsNothing() {
        service.markAttendance(EMAIL, request("2026-12-11", "absent", "   "));

        ArgumentCaptor<Attendance> captor = ArgumentCaptor.forClass(Attendance.class);
        verify(attendanceRepository).save(captor.capture());
        assertThat(captor.getValue().getNote()).isNull();
    }

    private static AttendanceRequest request(String date, String status, String note) {
        AttendanceRequest r = new AttendanceRequest();
        r.setScheduleId(7);
        r.setStudentId(20);
        r.setDate(date);
        r.setStatus(status);
        r.setNote(note);
        return r;
    }
}
