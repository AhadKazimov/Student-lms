package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.SectionAttendanceResponse;
import com.educationalproject.studentlms.dto.TeacherRef;
import com.educationalproject.studentlms.dto.TimetableEntryResponse;
import com.educationalproject.studentlms.entity.Attendance;
import com.educationalproject.studentlms.entity.Attendance.AttendanceStatus;
import com.educationalproject.studentlms.entity.Building;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.Classroom;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AttendanceRepository;
import com.educationalproject.studentlms.repository.ClassScheduleRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentTimetableServiceTest {

    static final String EMAIL = "ali@university.edu";

    @Mock UserRepository userRepository;
    @Mock StudentRepository studentRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock ClassScheduleRepository classScheduleRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;
    @Mock AttendanceRepository attendanceRepository;
    @Mock AttendanceWarning warning;
    @InjectMocks StudentTimetableService service;

    Student student;
    CourseSection cs101;
    CourseSection ma101;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(3);
        student = new Student();
        student.setId(1);
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(studentRepository.findByUserId(3)).thenReturn(Optional.of(student));

        Semester fall = new Semester();
        fall.setId(1);
        fall.setName("Fall 2026");
        cs101 = section(10, "CS101", "Intro to Programming", "A", fall);
        ma101 = section(20, "MA101", "Calculus I", "B", fall);
    }

    @Nested
    class WeeklySchedule {

        @Test
        void sortsMondayToSundayThenByStartTime() {
            when(classScheduleRepository.findWeeklyScheduleForStudent(1, null)).thenReturn(List.of(
                    schedule(1, cs101, "WEDNESDAY", "09:00", "10:30"),
                    schedule(2, ma101, "MONDAY", "13:00", "14:30"),
                    schedule(3, cs101, "MONDAY", "09:00", "10:30"),
                    schedule(4, ma101, "SUNDAY", "08:00", "09:00")));

            List<TimetableEntryResponse> result = service.getWeeklySchedule(EMAIL, null);

            assertThat(result).extracting(TimetableEntryResponse::getScheduleId).containsExactly(3, 2, 1, 4);
        }

        @Test
        void fillsCourseRoomSemesterAndTeachers() {
            when(classScheduleRepository.findWeeklyScheduleForStudent(1, null))
                    .thenReturn(List.of(schedule(1, cs101, "MONDAY", "09:00", "10:30")));
            when(teacherCourseSectionRepository.findWithTeachersBySectionIds(List.of(10))).thenReturn(List.of(
                    assignment(cs101, 101, "Nigar", "Huseynova"), assignment(cs101, 102, "Rashad", "Aliyev")));

            TimetableEntryResponse e = service.getWeeklySchedule(EMAIL, null).get(0);

            assertThat(e.getDayOfWeek()).isEqualTo("MONDAY");
            assertThat(e.getStartTime()).isEqualTo(LocalTime.of(9, 0));
            assertThat(e.getEndTime()).isEqualTo(LocalTime.of(10, 30));
            assertThat(e.getCourseSectionId()).isEqualTo(10);
            assertThat(e.getCourseCode()).isEqualTo("CS101");
            assertThat(e.getCourseName()).isEqualTo("Intro to Programming");
            assertThat(e.getSectionCode()).isEqualTo("A");
            assertThat(e.getSemester()).isEqualTo("Fall 2026");
            assertThat(e.getBuilding()).isEqualTo("Main");
            assertThat(e.getRoomNumber()).isEqualTo("101");
            assertThat(e.getTeachers()).extracting(TeacherRef::id, TeacherRef::name)
                    .containsExactly(tuple(101, "Nigar Huseynova"), tuple(102, "Rashad Aliyev"));
        }

        @Test
        void sectionWithoutTeacherHasEmptyList() {
            when(classScheduleRepository.findWeeklyScheduleForStudent(1, null))
                    .thenReturn(List.of(schedule(1, cs101, "MONDAY", "09:00", "10:30")));

            assertThat(service.getWeeklySchedule(EMAIL, null).get(0).getTeachers()).isEmpty();
        }

        @Test
        void passesSemesterFilterToQuery() {
            service.getWeeklySchedule(EMAIL, 7);

            verify(classScheduleRepository).findWeeklyScheduleForStudent(1, 7);
        }

        @Test
        void noClassesSkipsTeacherLookup() {
            assertThat(service.getWeeklySchedule(EMAIL, null)).isEmpty();
            verify(teacherCourseSectionRepository, never()).findWithTeachersBySectionIds(anyCollection());
        }

        @Test
        void userWithoutStudentProfileIsRejected() {
            when(studentRepository.findByUserId(3)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getWeeklySchedule(EMAIL, null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("No student profile for this user");
        }
    }

    @Nested
    class AttendanceRecord {

        @Test
        void countsEachStatusAndRateCountsLateAsAttended() {
            Enrollment e = enrollment(100, cs101);
            ClassSchedule mon = schedule(1, cs101, "MONDAY", "09:00", "10:30");
            when(enrollmentRepository.findByStudentId(1)).thenReturn(List.of(e));
            when(attendanceRepository.findWithScheduleByEnrollmentIds(List.of(100))).thenReturn(List.of(
                    mark(e, mon, "2026-09-29", AttendanceStatus.PRESENT, null),
                    mark(e, mon, "2026-09-22", AttendanceStatus.LATE, "10 min late"),
                    mark(e, mon, "2026-09-15", AttendanceStatus.ABSENT, null),
                    mark(e, mon, "2026-09-08", AttendanceStatus.EXCUSED, "Doctor's note"),
                    mark(e, mon, "2026-09-01", AttendanceStatus.PRESENT, null),
                    mark(e, mon, "2026-08-25", AttendanceStatus.PRESENT, null)));

            SectionAttendanceResponse r = service.getAttendance(EMAIL, null).get(0);

            assertThat(r.getCourseCode()).isEqualTo("CS101");
            assertThat(r.getPresent()).isEqualTo(3);
            assertThat(r.getLate()).isEqualTo(1);
            assertThat(r.getAbsent()).isEqualTo(1);
            assertThat(r.getExcused()).isEqualTo(1);
            assertThat(r.getTotal()).isEqualTo(6);
            assertThat(r.getAttendanceRate()).isEqualByComparingTo("66.7"); // 4 of 6
        }

        @Test
        void recordsKeepQueryOrderWithTimesAndNotes() {
            Enrollment e = enrollment(100, cs101);
            ClassSchedule mon = schedule(1, cs101, "MONDAY", "09:00", "10:30");
            when(enrollmentRepository.findByStudentId(1)).thenReturn(List.of(e));
            when(attendanceRepository.findWithScheduleByEnrollmentIds(List.of(100))).thenReturn(List.of(
                    mark(e, mon, "2026-09-14", AttendanceStatus.LATE, "Bus delay"),
                    mark(e, mon, "2026-09-07", AttendanceStatus.PRESENT, null)));

            var records = service.getAttendance(EMAIL, null).get(0).getRecords();

            assertThat(records).extracting(rec -> rec.getDate().toString()).containsExactly("2026-09-14", "2026-09-07");
            assertThat(records.get(0).getDayOfWeek()).isEqualTo("MONDAY");
            assertThat(records.get(0).getStartTime()).isEqualTo(LocalTime.of(9, 0));
            assertThat(records.get(0).getStatus()).isEqualTo("LATE");
            assertThat(records.get(0).getNote()).isEqualTo("Bus delay");
        }

        @Test
        void sectionWithNothingMarkedHasZeroCountsAndNoRate() {
            when(enrollmentRepository.findByStudentId(1)).thenReturn(List.of(enrollment(100, cs101)));

            SectionAttendanceResponse r = service.getAttendance(EMAIL, null).get(0);

            assertThat(r.getTotal()).isZero();
            assertThat(r.getAttendanceRate()).isNull();
            assertThat(r.getRecords()).isEmpty();
        }

        @Test
        void groupsBySectionSortedByCourseCode() {
            Enrollment math = enrollment(200, ma101);
            Enrollment cs = enrollment(100, cs101);
            when(enrollmentRepository.findByStudentId(1)).thenReturn(List.of(math, cs));
            when(attendanceRepository.findWithScheduleByEnrollmentIds(List.of(200, 100))).thenReturn(List.of(
                    mark(math, schedule(2, ma101, "TUESDAY", "11:00", "12:00"), "2026-09-09", AttendanceStatus.ABSENT, null),
                    mark(cs, schedule(1, cs101, "MONDAY", "09:00", "10:30"), "2026-09-08", AttendanceStatus.PRESENT, null)));

            List<SectionAttendanceResponse> result = service.getAttendance(EMAIL, null);

            assertThat(result).extracting(SectionAttendanceResponse::getCourseCode).containsExactly("CS101", "MA101");
            assertThat(result.get(0).getAttendanceRate()).isEqualByComparingTo("100.0");
            assertThat(result.get(1).getAttendanceRate()).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void filterBySectionReturnsOnlyThatSection() {
            when(enrollmentRepository.findByStudentIdAndCourseSectionId(1, 20))
                    .thenReturn(Optional.of(enrollment(200, ma101)));

            List<SectionAttendanceResponse> result = service.getAttendance(EMAIL, 20);

            assertThat(result).singleElement().extracting(SectionAttendanceResponse::getCourseSectionId).isEqualTo(20);
            verify(enrollmentRepository, never()).findByStudentId(any());
        }

        @Test
        void sectionStudentIsNotEnrolledInIsForbidden() {
            when(enrollmentRepository.findByStudentIdAndCourseSectionId(1, 99)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getAttendance(EMAIL, 99))
                    .isInstanceOf(SecurityException.class)
                    .hasMessage("You are not enrolled in this course section");
        }

        @Test
        void noEnrollmentsGivesEmptyList() {
            assertThat(service.getAttendance(EMAIL, null)).isEmpty();
            verify(attendanceRepository, never()).findWithScheduleByEnrollmentIds(anyCollection());
        }
    }

    // ---------- helpers ----------

    private static CourseSection section(int id, String code, String name, String sectionCode, Semester semester) {
        Course course = new Course();
        course.setCourseCode(code);
        course.setCourseName(name);
        CourseSection s = new CourseSection();
        s.setId(id);
        s.setCourse(course);
        s.setSectionCode(sectionCode);
        s.setSemester(semester);
        return s;
    }

    private static ClassSchedule schedule(int id, CourseSection sec, String day, String start, String end) {
        Building b = new Building();
        b.setName("Main");
        Classroom room = new Classroom();
        room.setBuilding(b);
        room.setRoomNumber("101");
        ClassSchedule s = new ClassSchedule();
        s.setId(id);
        s.setCourseSection(sec);
        s.setClassroom(room);
        s.setDayOfWeek(day);
        s.setStartTime(LocalTime.parse(start));
        s.setEndTime(LocalTime.parse(end));
        return s;
    }

    private static TeacherCourseSection assignment(CourseSection sec, int teacherId, String first, String last) {
        User u = new User();
        u.setFirstName(first);
        u.setLastName(last);
        Teacher t = new Teacher();
        t.setId(teacherId);
        t.setUser(u);
        TeacherCourseSection tcs = new TeacherCourseSection();
        tcs.setTeacher(t);
        tcs.setCourseSection(sec);
        return tcs;
    }

    private Enrollment enrollment(int id, CourseSection sec) {
        Enrollment e = new Enrollment();
        e.setId(id);
        e.setStudent(student);
        e.setCourseSection(sec);
        e.setStatus("ACTIVE");
        return e;
    }

    private static Attendance mark(Enrollment e, ClassSchedule s, String date, AttendanceStatus status, String note) {
        Attendance a = new Attendance();
        a.setEnrollment(e);
        a.setSchedule(s);
        a.setDate(LocalDate.parse(date));
        a.setStatus(status);
        a.setNote(note);
        return a;
    }
}
