package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.service.AuditService;
import com.educationalproject.studentlms.service.AdminAcademicService;
import com.educationalproject.studentlms.repository.TeacherScheduleConflict;
import com.educationalproject.studentlms.repository.ScheduleClash;
import com.educationalproject.studentlms.entity.User;
import java.util.List;
import com.educationalproject.studentlms.dto.AssignTeacherRequest;
import com.educationalproject.studentlms.dto.BuildingRequest;
import com.educationalproject.studentlms.dto.ClassroomRequest;
import com.educationalproject.studentlms.dto.ClassScheduleRequest;
import com.educationalproject.studentlms.dto.CourseRequest;
import com.educationalproject.studentlms.dto.CourseSectionRequest;
import com.educationalproject.studentlms.entity.Building;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.Classroom;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.repository.BuildingRepository;
import com.educationalproject.studentlms.repository.ClassScheduleRepository;
import com.educationalproject.studentlms.repository.ClassroomRepository;
import com.educationalproject.studentlms.repository.CourseRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.DepartmentRepository;
import com.educationalproject.studentlms.repository.SemesterRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The admin academic endpoints keep their logic in the controller, so they are tested directly. */
@ExtendWith(MockitoExtension.class)
class AdminAcademicControllerTest {

    @Mock CourseRepository courseRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock CourseSectionRepository courseSectionRepository;
    @Mock SemesterRepository semesterRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock BuildingRepository buildingRepository;
    @Mock ClassroomRepository classroomRepository;
    @Mock ClassScheduleRepository classScheduleRepository;

    @Mock AuditService audit;
    @Mock com.educationalproject.studentlms.service.DropNotice dropNotice;
    @Mock com.educationalproject.studentlms.service.WaitlistService waitlist;
    @InjectMocks AdminAcademicService service;
    AdminAcademicController controller;

    @BeforeEach
    void setUp() {
        controller = new AdminAcademicController(service, waitlist);
        Department dept = new Department();
        dept.setId(1);
        Course course = new Course();
        course.setId(2);
        Semester semester = new Semester();
        semester.setId(3);
        Teacher teacher = new Teacher();
        teacher.setId(100);
        User teacherUser = new User();
        teacherUser.setFirstName("Nigar");
        teacherUser.setLastName("Huseynova");
        teacherUser.setRole(User.Role.TEACHER);
        teacher.setUser(teacherUser);
        CourseSection section = new CourseSection();
        section.setId(5);
        section.setSectionCode("CS101-A");
        section.setSemester(semester);
        Building building = new Building();
        building.setId(6);
        Classroom classroom = new Classroom();
        classroom.setId(7);
        classroom.setRoomNumber("101");

        lenient().when(departmentRepository.findById(1)).thenReturn(Optional.of(dept));
        lenient().when(courseRepository.findById(2)).thenReturn(Optional.of(course));
        lenient().when(semesterRepository.findById(3)).thenReturn(Optional.of(semester));
        lenient().when(teacherRepository.findById(100)).thenReturn(Optional.of(teacher));
        lenient().when(courseSectionRepository.findById(5)).thenReturn(Optional.of(section));
        lenient().when(courseSectionRepository.findByIdForUpdate(5)).thenReturn(Optional.of(section));
        lenient().when(buildingRepository.findById(6)).thenReturn(Optional.of(building));
        lenient().when(classroomRepository.findByIdForUpdate(7)).thenReturn(Optional.of(classroom));

        lenient().when(courseRepository.save(any(Course.class))).thenAnswer(inv -> withId(inv.getArgument(0), 20));
        lenient().when(courseSectionRepository.save(any(CourseSection.class))).thenAnswer(inv -> withId(inv.getArgument(0), 21));
        lenient().when(buildingRepository.save(any(Building.class))).thenAnswer(inv -> withId(inv.getArgument(0), 22));
        lenient().when(classroomRepository.save(any(Classroom.class))).thenAnswer(inv -> withId(inv.getArgument(0), 23));
        lenient().when(classScheduleRepository.save(any(ClassSchedule.class))).thenAnswer(inv -> withId(inv.getArgument(0), 24));
    }

    @Nested
    class Courses {
        @Test
        void createsCourseWithTrimmedUppercaseCode() {
            String body = controller.createCourse(course(" cs201 ", " Data Structures ", 4)).getBody();

            ArgumentCaptor<Course> captor = ArgumentCaptor.forClass(Course.class);
            verify(courseRepository).save(captor.capture());
            assertThat(captor.getValue().getCourseCode()).isEqualTo("CS201");
            assertThat(captor.getValue().getCourseName()).isEqualTo("Data Structures");
            assertThat(captor.getValue().getCredits()).isEqualTo(4);
            assertThat(body).isEqualTo("Course created with ID: 20");
        }

        @Test
        void duplicateCodeIsAConflict() {
            when(courseRepository.existsByCourseCodeIgnoreCase("CS201")).thenReturn(true);

            assertThatThrownBy(() -> controller.createCourse(course("cs201", "Again", 4)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("A course with code CS201 already exists");
            verify(courseRepository, never()).save(any());
        }

        @Test
        void missingCodeIsBadRequest() {
            assertThatThrownBy(() -> controller.createCourse(course(null, "Name", 4)))
                    .hasMessage("courseCode is required");
        }

        @Test
        void missingNameIsBadRequest() {
            assertThatThrownBy(() -> controller.createCourse(course("CS1", "  ", 4)))
                    .hasMessage("courseName is required");
        }

        @ParameterizedTest
        @ValueSource(ints = {-1, 31})
        void creditsOutOfRangeIsBadRequest(int credits) {
            assertThatThrownBy(() -> controller.createCourse(course("CS1", "Name", credits)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("credits must be between 0 and 30");
        }

        @Test
        void missingCreditsIsBadRequest() {
            assertThatThrownBy(() -> controller.createCourse(course("CS1", "Name", null)))
                    .hasMessage("credits is required");
        }

        @Test
        void missingDepartmentIsBadRequest() {
            CourseRequest r = course("CS1", "Name", 3);
            r.setDepartmentId(null);
            assertThatThrownBy(() -> controller.createCourse(r)).hasMessage("departmentId is required");
        }
    }

    @Nested
    class Sections {
        @Test
        void createsActiveSection() {
            controller.createCourseSection(section("A1", 30));

            ArgumentCaptor<CourseSection> captor = ArgumentCaptor.forClass(CourseSection.class);
            verify(courseSectionRepository).save(captor.capture());
            assertThat(captor.getValue().getStatus()).isEqualTo("ACTIVE");
            assertThat(captor.getValue().getCapacity()).isEqualTo(30);
            assertThat(captor.getValue().getSectionCode()).isEqualTo("A1");
        }

        @Test
        void capacityIsOptional() {
            controller.createCourseSection(section("A1", null));
            verify(courseSectionRepository).save(any(CourseSection.class));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -5})
        void nonPositiveCapacityIsBadRequest(int capacity) {
            assertThatThrownBy(() -> controller.createCourseSection(section("A1", capacity)))
                    .hasMessage("capacity must be between 1 and 10000");
            verify(courseSectionRepository, never()).save(any());
        }

        @Test
        void missingSectionCodeIsBadRequest() {
            assertThatThrownBy(() -> controller.createCourseSection(section(" ", 30)))
                    .hasMessage("sectionCode is required");
        }

        @Test
        void missingSemesterIsBadRequest() {
            CourseSectionRequest r = section("A1", 30);
            r.setSemesterId(null);
            assertThatThrownBy(() -> controller.createCourseSection(r)).hasMessage("semesterId is required");
        }
    }

    @Nested
    class TeacherAssignment {
        @Test
        void assignsTeacherAsPrimary() {
            String body = controller.assignTeacher(assign(100, 5)).getBody();

            ArgumentCaptor<TeacherCourseSection> captor = ArgumentCaptor.forClass(TeacherCourseSection.class);
            verify(teacherCourseSectionRepository).save(captor.capture());
            assertThat(captor.getValue().getRole()).isEqualTo("PRIMARY");
            assertThat(body).isEqualTo("Teacher 100 assigned to section 5");
        }

        @Test
        void assigningTwiceIsAConflict() {
            when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(true);

            assertThatThrownBy(() -> controller.assignTeacher(assign(100, 5)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("This teacher is already assigned to this course section");
            verify(teacherCourseSectionRepository, never()).save(any());
        }

        @Test
        void assigningTeacherWhoIsBusyAtThoseTimesIsAConflict() {
            ClassSchedule ofSection = slot("TUESDAY", "10:00", "11:30", "CS101-A");
            ClassSchedule teachersOther = slot("TUESDAY", "11:00", "12:00", "MA101-B");
            when(classScheduleRepository.findAssignmentClashes(100, 5))
                    .thenReturn(List.of(new ScheduleClash(ofSection, teachersOther)));

            assertThatThrownBy(() -> controller.assignTeacher(assign(100, 5)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Teacher Nigar Huseynova already teaches at that time: this section meets "
                            + "TUESDAY 10:00-11:30, which overlaps TUESDAY 11:00-12:00 (section MA101-B)");
            verify(teacherCourseSectionRepository, never()).save(any());
        }

        @Test
        void missingIdsAreBadRequest() {
            assertThatThrownBy(() -> controller.assignTeacher(assign(null, 5))).hasMessage("teacherId is required");
            assertThatThrownBy(() -> controller.assignTeacher(assign(100, null))).hasMessage("courseSectionId is required");
        }

        @Test
        void unknownTeacherIsBadRequest() {
            when(teacherRepository.findById(999)).thenReturn(Optional.empty());
            assertThatThrownBy(() -> controller.assignTeacher(assign(999, 5))).hasMessageContaining("Teacher not found");
        }
    }

    @Nested
    class BuildingsAndClassrooms {
        @Test
        void createsBuilding() {
            BuildingRequest r = new BuildingRequest();
            r.setName(" Main Building ");
            r.setAddress("  ");

            assertThat(controller.createBuilding(r).getBody()).isEqualTo("Building created with ID: 22");
            ArgumentCaptor<Building> captor = ArgumentCaptor.forClass(Building.class);
            verify(buildingRepository).save(captor.capture());
            assertThat(captor.getValue().getName()).isEqualTo("Main Building");
            assertThat(captor.getValue().getAddress()).isNull();
        }

        @Test
        void buildingNeedsName() {
            assertThatThrownBy(() -> controller.createBuilding(new BuildingRequest())).hasMessage("name is required");
        }

        @Test
        void createsClassroom() {
            assertThat(controller.createClassroom(classroom("101", 40)).getBody()).isEqualTo("Classroom created with ID: 23");
        }

        @Test
        void classroomNeedsRoomNumber() {
            assertThatThrownBy(() -> controller.createClassroom(classroom(null, 40))).hasMessage("roomNumber is required");
        }

        @Test
        void classroomCapacityMustBePositive() {
            assertThatThrownBy(() -> controller.createClassroom(classroom("101", 0)))
                    .hasMessage("capacity must be between 1 and 10000");
        }
    }

    @Nested
    class Schedules {
        @Test
        void createsSchedule() {
            ClassScheduleRequest r = schedule("wednesday", "09:00", "10:30");

            assertThat(controller.createClassSchedule(r).getBody()).isEqualTo("Class schedule created with ID: 24");
            ArgumentCaptor<ClassSchedule> captor = ArgumentCaptor.forClass(ClassSchedule.class);
            verify(classScheduleRepository).save(captor.capture());
            assertThat(captor.getValue().getDayOfWeek()).isEqualTo("WEDNESDAY");
            assertThat(captor.getValue().getStartTime()).isEqualTo(LocalTime.of(9, 0));
            assertThat(captor.getValue().getEndTime()).isEqualTo(LocalTime.of(10, 30));
        }

        @Test
        void endMustBeAfterStart() {
            assertThatThrownBy(() -> controller.createClassSchedule(schedule("MONDAY", "10:00", "10:00")))
                    .hasMessage("endTime must be after startTime");
        }

        @Test
        void looksForConflictsInSameRoomDayAndSemester() {
            controller.createClassSchedule(schedule("wednesday", "09:00", "10:30"));

            verify(classScheduleRepository).findRoomConflicts(7, "WEDNESDAY", 3, LocalTime.of(9, 0), LocalTime.of(10, 30));
        }

        @Test
        void doubleBookedRoomIsAConflict() {
            ClassSchedule existing = new ClassSchedule();
            existing.setId(1);
            existing.setStartTime(LocalTime.of(9, 0));
            existing.setEndTime(LocalTime.of(10, 30));
            CourseSection other = new CourseSection();
            other.setSectionCode("MA101-B");
            existing.setCourseSection(other);
            when(classScheduleRepository.findRoomConflicts(7, "MONDAY", 3, LocalTime.of(10, 0), LocalTime.of(11, 0)))
                    .thenReturn(List.of(existing));

            assertThatThrownBy(() -> controller.createClassSchedule(schedule("monday", "10:00", "11:00")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Room 101 is already booked on MONDAY 09:00-10:30 (schedule 1, section MA101-B)");
            verify(classScheduleRepository, never()).save(any());
        }

        @Test
        void sectionAlreadyMeetingAtThatTimeIsAConflict() {
            when(classScheduleRepository.findSectionConflicts(5, "THURSDAY", LocalTime.of(14, 0), LocalTime.of(15, 0)))
                    .thenReturn(List.of(slot("THURSDAY", "13:30", "14:30", "CS101-A")));

            assertThatThrownBy(() -> controller.createClassSchedule(schedule("thursday", "14:00", "15:00")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Section CS101-A already meets at that time: THURSDAY 13:30-14:30");
            verify(classScheduleRepository, never()).save(any());
        }

        @Test
        void teacherAlreadyTeachingAtThatTimeIsAConflict() {
            Teacher busy = new Teacher();
            User u = new User();
            u.setFirstName("Nigar");
            u.setLastName("Huseynova");
            busy.setUser(u);
            when(classScheduleRepository.findTeacherConflicts(5, 3, "FRIDAY", LocalTime.of(9, 0), LocalTime.of(10, 0)))
                    .thenReturn(List.of(new TeacherScheduleConflict(busy, slot("FRIDAY", "09:30", "11:00", "PH101-C"))));

            assertThatThrownBy(() -> controller.createClassSchedule(schedule("friday", "09:00", "10:00")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Teacher Nigar Huseynova already teaches at that time: FRIDAY 09:30-11:00 (section PH101-C)");
            verify(classScheduleRepository, never()).save(any());
        }

        @Test
        void unknownClassroomIsBadRequest() {
            ClassScheduleRequest r = schedule("MONDAY", "09:00", "10:00");
            r.setClassroomId(99);
            when(classroomRepository.findByIdForUpdate(99)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> controller.createClassSchedule(r)).hasMessageContaining("Classroom not found");
        }

        @Test
        void missingClassroomIsBadRequest() {
            ClassScheduleRequest r = schedule("MONDAY", "09:00", "10:00");
            r.setClassroomId(null);
            assertThatThrownBy(() -> controller.createClassSchedule(r)).hasMessage("classroomId is required");
        }
    }

    // ---------- helpers ----------

    private static ClassSchedule slot(String day, String start, String end, String sectionCode) {
        CourseSection cs = new CourseSection();
        cs.setSectionCode(sectionCode);
        ClassSchedule s = new ClassSchedule();
        s.setDayOfWeek(day);
        s.setStartTime(LocalTime.parse(start));
        s.setEndTime(LocalTime.parse(end));
        s.setCourseSection(cs);
        return s;
    }

    private static <T> T withId(T entity, int id) {
        try {
            entity.getClass().getMethod("setId", Integer.class).invoke(entity, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return entity;
    }

    private static CourseRequest course(String code, String name, Integer credits) {
        CourseRequest r = new CourseRequest();
        r.setDepartmentId(1);
        r.setCourseCode(code);
        r.setCourseName(name);
        r.setCredits(credits);
        return r;
    }

    private static CourseSectionRequest section(String code, Integer capacity) {
        CourseSectionRequest r = new CourseSectionRequest();
        r.setCourseId(2);
        r.setSemesterId(3);
        r.setSectionCode(code);
        r.setCapacity(capacity);
        return r;
    }

    private static AssignTeacherRequest assign(Integer teacherId, Integer sectionId) {
        AssignTeacherRequest r = new AssignTeacherRequest();
        r.setTeacherId(teacherId);
        r.setCourseSectionId(sectionId);
        return r;
    }

    private static ClassroomRequest classroom(String room, Integer capacity) {
        ClassroomRequest r = new ClassroomRequest();
        r.setBuildingId(6);
        r.setRoomNumber(room);
        r.setCapacity(capacity);
        return r;
    }

    private static ClassScheduleRequest schedule(String day, String start, String end) {
        ClassScheduleRequest r = new ClassScheduleRequest();
        r.setCourseSectionId(5);
        r.setClassroomId(7);
        r.setDayOfWeek(day);
        r.setStartTime(start);
        r.setEndTime(end);
        return r;
    }
}
