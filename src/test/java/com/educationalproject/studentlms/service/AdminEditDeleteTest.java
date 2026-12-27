package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.BuildingRequest;
import com.educationalproject.studentlms.dto.ClassScheduleRequest;
import com.educationalproject.studentlms.dto.ClassroomRequest;
import com.educationalproject.studentlms.dto.CourseRequest;
import com.educationalproject.studentlms.dto.UpdateSectionRequest;
import com.educationalproject.studentlms.entity.Building;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.Classroom;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminEditDeleteTest {

    @Mock CourseRepository courseRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock CourseSectionRepository courseSectionRepository;
    @Mock SemesterRepository semesterRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock BuildingRepository buildingRepository;
    @Mock ClassroomRepository classroomRepository;
    @Mock ClassScheduleRepository classScheduleRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock AssessmentRepository assessmentRepository;
    @Mock MaterialRepository materialRepository;
    @Mock com.educationalproject.studentlms.repository.AnnouncementRepository announcementRepository;
    @Mock ExamSubmissionRepository examSubmissionRepository;
    @Mock TeacherFeedbackRepository teacherFeedbackRepository;
    @Mock AttendanceRepository attendanceRepository;
    @Mock AuditService audit;
    @Mock DropNotice dropNotice;
    @Mock WaitlistService waitlist;
    @Mock TranscriptService transcripts;
    @Mock StudyPlanService studyPlans;
    @Mock com.educationalproject.studentlms.repository.StudentRepository students;
    @InjectMocks AdminAcademicService service;

    Course course;
    CourseSection section;
    Classroom room;
    Building building;
    ClassSchedule schedule;

    @BeforeEach
    void setUp() {
        Department dept = new Department();
        dept.setId(1);
        lenient().when(departmentRepository.findById(1)).thenReturn(Optional.of(dept));

        course = new Course();
        course.setId(10);
        course.setCourseCode("CS101");
        lenient().when(courseRepository.findById(10)).thenReturn(Optional.of(course));

        Semester fall = new Semester();
        fall.setId(3);
        section = new CourseSection();
        section.setId(5);
        section.setSectionCode("A");
        section.setCourse(course);
        section.setSemester(fall);
        section.setCapacity(30);
        section.setStatus("ACTIVE");
        lenient().when(courseSectionRepository.findByIdForUpdate(5)).thenReturn(Optional.of(section));

        building = new Building();
        building.setId(20);
        building.setName("Main");
        lenient().when(buildingRepository.findById(20)).thenReturn(Optional.of(building));

        room = new Classroom();
        room.setId(7);
        room.setRoomNumber("101");
        room.setBuilding(building);
        lenient().when(classroomRepository.findById(7)).thenReturn(Optional.of(room));
        lenient().when(classroomRepository.findByIdForUpdate(7)).thenReturn(Optional.of(room));

        schedule = new ClassSchedule();
        schedule.setId(40);
        schedule.setCourseSection(section);
        schedule.setClassroom(room);
        schedule.setDayOfWeek("MONDAY");
        schedule.setStartTime(LocalTime.of(9, 0));
        schedule.setEndTime(LocalTime.of(10, 30));
        lenient().when(classScheduleRepository.findById(40)).thenReturn(Optional.of(schedule));
    }

    @Nested
    class Courses {

        @Test
        void updatesFields() {
            service.updateCourse(10, courseRequest(" cs102 ", "Algorithms", 5));

            assertThat(course.getCourseCode()).isEqualTo("CS102");
            assertThat(course.getCourseName()).isEqualTo("Algorithms");
            assertThat(course.getCredits()).isEqualTo(5);
            verify(courseRepository).save(course);
        }

        @Test
        void codeTakenByAnotherCourseIsAConflict() {
            when(courseRepository.existsByCourseCodeIgnoreCaseAndIdNot("MA101", 10)).thenReturn(true);

            assertThatThrownBy(() -> service.updateCourse(10, courseRequest("ma101", "x", 3)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("A course with code MA101 already exists");
        }

        @Test
        void unknownCourseIsBadRequest() {
            assertThatThrownBy(() -> service.updateCourse(99, courseRequest("X1", "x", 3)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("Course not found: 99");
        }

        @Test
        void deleteRefusedWhileItHasSections() {
            when(courseSectionRepository.existsByCourseId(10)).thenReturn(true);

            assertThatThrownBy(() -> service.deleteCourse(10))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Course CS101 has sections; delete them first");
            verify(courseRepository, never()).delete(any());
        }

        @Test
        void deletesCourseWithoutSections() {
            service.deleteCourse(10);

            verify(courseRepository).delete(course);
        }
    }

    @Nested
    class Sections {

        @Test
        void updatesCodeCapacityAndStatus() {
            when(enrollmentRepository.countByCourseSectionIdAndStatus(5, "ACTIVE")).thenReturn(12L);

            service.updateSection(5, sectionRequest("A2", 20, "closed"));

            assertThat(section.getSectionCode()).isEqualTo("A2");
            assertThat(section.getCapacity()).isEqualTo(20);
            assertThat(section.getStatus()).isEqualTo("CLOSED");
        }

        @Test
        void capacityBelowEnrolledIsAConflict() {
            when(enrollmentRepository.countByCourseSectionIdAndStatus(5, "ACTIVE")).thenReturn(25L);

            assertThatThrownBy(() -> service.updateSection(5, sectionRequest("A", 20, "ACTIVE")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("capacity 20 is below the 25 students already enrolled");
            assertThat(section.getCapacity()).isEqualTo(30);
        }

        @Test
        void unknownStatusIsBadRequest() {
            assertThatThrownBy(() -> service.updateSection(5, sectionRequest("A", 30, "paused")))
                    .hasMessage("status must be one of ACTIVE, CLOSED, CANCELLED");
        }

        @Test
        void deleteListsEverythingThatBlocksIt() {
            when(enrollmentRepository.existsByCourseSectionId(5)).thenReturn(true);
            when(assessmentRepository.existsByCourseSectionId(5)).thenReturn(true);
            when(classScheduleRepository.existsByCourseSectionId(5)).thenReturn(true);

            assertThatThrownBy(() -> service.deleteSection(5))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Section A has enrollments, assessments, class schedules; it cannot be deleted. "
                            + "Set its status to CANCELLED instead");
            verify(courseSectionRepository, never()).delete(any());
        }

        @Test
        void deletingEmptySectionAlsoRemovesTeacherAssignments() {
            List<TeacherCourseSection> assignments = List.of(new TeacherCourseSection());
            when(teacherCourseSectionRepository.findByCourseSectionId(5)).thenReturn(assignments);

            service.deleteSection(5);

            verify(teacherCourseSectionRepository).deleteAll(assignments);
            verify(courseSectionRepository).delete(section);
        }

        @Test
        void unassignUnknownTeacherIsBadRequest() {
            assertThatThrownBy(() -> service.unassignTeacher(5, 100))
                    .hasMessage("Teacher 100 is not assigned to section 5");
        }
    }

    @Nested
    class BuildingsAndRooms {

        @Test
        void buildingWithRoomsCannotBeDeleted() {
            when(classroomRepository.existsByBuildingId(20)).thenReturn(true);

            assertThatThrownBy(() -> service.deleteBuilding(20))
                    .hasMessage("Building Main has classrooms; delete them first");
        }

        @Test
        void renamesBuilding() {
            BuildingRequest r = new BuildingRequest();
            r.setName(" North Wing ");
            r.setVersion(0);
            service.updateBuilding(20, r);

            assertThat(building.getName()).isEqualTo("North Wing");
        }

        @Test
        void roomCannotMoveToAnotherBuilding() {
            ClassroomRequest r = new ClassroomRequest();
            r.setVersion(0);
            r.setBuildingId(21);
            r.setRoomNumber("101");

            assertThatThrownBy(() -> service.updateClassroom(7, r))
                    .hasMessage("buildingId cannot be changed; create a new classroom instead");
        }

        @Test
        void roomInTimetableCannotBeDeleted() {
            when(classScheduleRepository.existsByClassroomId(7)).thenReturn(true);

            assertThatThrownBy(() -> service.deleteClassroom(7))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Room 101 is used in the timetable; move or delete those classes first");
        }
    }

    @Nested
    class Schedules {

        @Test
        void movingToAFreeSlotSaves() {
            service.updateClassSchedule(40, scheduleRequest(null, "monday", "11:00", "12:30"));

            assertThat(schedule.getStartTime()).isEqualTo(LocalTime.of(11, 0));
            assertThat(schedule.getEndTime()).isEqualTo(LocalTime.of(12, 30));
            verify(classScheduleRepository).save(schedule);
        }

        @Test
        void itsOwnCurrentSlotIsNotAClash() {
            when(classScheduleRepository.findRoomConflicts(7, "MONDAY", 3, LocalTime.of(9, 0), LocalTime.of(11, 0)))
                    .thenReturn(List.of(schedule));
            when(classScheduleRepository.findSectionConflicts(5, "MONDAY", LocalTime.of(9, 0), LocalTime.of(11, 0)))
                    .thenReturn(List.of(schedule));

            service.updateClassSchedule(40, scheduleRequest(null, "MONDAY", "09:00", "11:00"));

            assertThat(schedule.getEndTime()).isEqualTo(LocalTime.of(11, 0));
        }

        @Test
        void clashWithAnotherClassIsStillAConflict() {
            ClassSchedule other = new ClassSchedule();
            other.setId(41);
            other.setStartTime(LocalTime.of(10, 30));
            other.setEndTime(LocalTime.of(12, 0));
            CourseSection b = new CourseSection();
            b.setSectionCode("B");
            other.setCourseSection(b);
            when(classScheduleRepository.findRoomConflicts(7, "MONDAY", 3, LocalTime.of(9, 0), LocalTime.of(11, 0)))
                    .thenReturn(List.of(schedule, other));

            assertThatThrownBy(() -> service.updateClassSchedule(40, scheduleRequest(null, "MONDAY", "09:00", "11:00")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Room 101 is already booked on MONDAY 10:30-12:00 (schedule 41, section B)");
            verify(classScheduleRepository, never()).save(any());
        }

        @Test
        void dayCannotChangeOnceAttendanceIsTaken() {
            when(attendanceRepository.existsByScheduleId(40)).thenReturn(true);

            assertThatThrownBy(() -> service.updateClassSchedule(40, scheduleRequest(null, "TUESDAY", "09:00", "10:30")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Attendance has already been taken for this class on MONDAY; the day cannot change. "
                            + "Create a new schedule instead");
        }

        @Test
        void timeCanChangeEvenWithAttendance() {
            lenient().when(attendanceRepository.existsByScheduleId(40)).thenReturn(true);

            service.updateClassSchedule(40, scheduleRequest(null, "MONDAY", "10:00", "11:30"));

            verify(classScheduleRepository).save(schedule);
        }

        @Test
        void sectionCannotChange() {
            assertThatThrownBy(() -> service.updateClassSchedule(40, scheduleRequest(6, "MONDAY", "09:00", "10:30")))
                    .hasMessage("courseSectionId cannot be changed; create a new schedule instead");
        }

        @Test
        void scheduleWithAttendanceCannotBeDeleted() {
            when(attendanceRepository.existsByScheduleId(40)).thenReturn(true);

            assertThatThrownBy(() -> service.deleteClassSchedule(40))
                    .hasMessage("This class has attendance records; it cannot be deleted");
            verify(classScheduleRepository, never()).delete(any());
        }
    }

    @Nested
    class Enrollments {

        Enrollment enrollment;

        @BeforeEach
        void enrollment() {
            enrollment = new Enrollment();
            enrollment.setId(300);
            enrollment.setCourseSection(section);
            enrollment.setStatus("ACTIVE");
            Student student = new Student();
            student.setId(40);
            enrollment.setStudent(student);
            if (section.getCourse() == null) {
                Course course = new Course();
                course.setId(2);
                course.setCourseCode("CS101");
                section.setCourse(course);
            }
            lenient().when(enrollmentRepository.findById(300)).thenReturn(Optional.of(enrollment));
        }

        @Test
        void dropMarksDroppedAndKeepsTheRecord() {
            service.dropEnrollment(300);

            assertThat(enrollment.getStatus()).isEqualTo("DROPPED");
            verify(enrollmentRepository).save(enrollment);
            verify(enrollmentRepository, never()).delete(any());
        }

        @ParameterizedTest
        @ValueSource(strings = {"DROPPED", "COMPLETED"})
        void onlyActiveCanBeDropped(String status) {
            enrollment.setStatus(status);

            assertThatThrownBy(() -> service.dropEnrollment(300))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Only an ACTIVE enrollment can be dropped; this one is " + status);
        }

        @Test
        void reinstateWhenThereIsRoom() {
            enrollment.setStatus("DROPPED");
            when(enrollmentRepository.countByCourseSectionIdAndStatus(5, "ACTIVE")).thenReturn(29L);

            service.reinstateEnrollment(300, false);

            assertThat(enrollment.getStatus()).isEqualTo("ACTIVE");
        }

        @Test
        void reinstateIntoFullSectionIsAConflict() {
            enrollment.setStatus("DROPPED");
            when(enrollmentRepository.countByCourseSectionIdAndStatus(5, "ACTIVE")).thenReturn(30L);

            assertThatThrownBy(() -> service.reinstateEnrollment(300, false))
                    .isInstanceOf(IllegalStateException.class).hasMessage("Section A is full");
            assertThat(enrollment.getStatus()).isEqualTo("DROPPED");
        }

        @Test
        void activeEnrollmentCannotBeReinstated() {
            assertThatThrownBy(() -> service.reinstateEnrollment(300, false))
                    .hasMessage("Only a DROPPED enrollment can be reinstated; this one is ACTIVE");
        }
    }

    // ---------- helpers ----------

    private static CourseRequest courseRequest(String code, String name, Integer credits) {
        CourseRequest r = new CourseRequest();
        r.setDepartmentId(1);
        r.setCourseCode(code);
        r.setCourseName(name);
        r.setCredits(credits);
        r.setVersion(0);
        return r;
    }

    private static UpdateSectionRequest sectionRequest(String code, Integer capacity, String status) {
        UpdateSectionRequest r = new UpdateSectionRequest();
        r.setSectionCode(code);
        r.setCapacity(capacity);
        r.setStatus(status);
        r.setVersion(0);
        return r;
    }

    private static ClassScheduleRequest scheduleRequest(Integer sectionId, String day, String start, String end) {
        ClassScheduleRequest r = new ClassScheduleRequest();
        r.setCourseSectionId(sectionId);
        r.setClassroomId(7);
        r.setDayOfWeek(day);
        r.setStartTime(start);
        r.setEndTime(end);
        r.setVersion(0);
        return r;
    }
}
