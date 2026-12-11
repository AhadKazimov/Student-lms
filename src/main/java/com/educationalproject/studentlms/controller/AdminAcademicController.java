package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.repository.TeacherScheduleConflict;
import com.educationalproject.studentlms.repository.ScheduleClash;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import com.educationalproject.studentlms.util.InputValidation;
import java.time.DayOfWeek;
import com.educationalproject.studentlms.util.RequestParsing;
import com.educationalproject.studentlms.dto.AssignTeacherRequest;
import com.educationalproject.studentlms.dto.BuildingRequest;
import com.educationalproject.studentlms.dto.ClassroomRequest;
import com.educationalproject.studentlms.dto.ClassScheduleRequest;
import com.educationalproject.studentlms.dto.CourseRequest;
import com.educationalproject.studentlms.dto.CourseSectionRequest;
import com.educationalproject.studentlms.entity.*;
import com.educationalproject.studentlms.repository.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalTime;

@RestController
@RequestMapping("/api/admin")
public class AdminAcademicController {

    private final CourseRepository courseRepository;
    private final DepartmentRepository departmentRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final SemesterRepository semesterRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;
    private final TeacherRepository teacherRepository;
    private final BuildingRepository buildingRepository;
    private final ClassroomRepository classroomRepository;
    private final ClassScheduleRepository classScheduleRepository;

    public AdminAcademicController(CourseRepository courseRepository,
                                   DepartmentRepository departmentRepository,
                                   CourseSectionRepository courseSectionRepository,
                                   SemesterRepository semesterRepository,
                                   TeacherCourseSectionRepository teacherCourseSectionRepository,
                                   TeacherRepository teacherRepository,
                                   BuildingRepository buildingRepository,
                                   ClassroomRepository classroomRepository,
                                   ClassScheduleRepository classScheduleRepository) {
        this.courseRepository = courseRepository;
        this.departmentRepository = departmentRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.semesterRepository = semesterRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.teacherRepository = teacherRepository;
        this.buildingRepository = buildingRepository;
        this.classroomRepository = classroomRepository;
        this.classScheduleRepository = classScheduleRepository;
    }

    @PostMapping("/courses")
    public ResponseEntity<String> createCourse(@RequestBody CourseRequest request) {
        InputValidation.requireValue(request.getDepartmentId(), "departmentId");
        String courseCode = InputValidation.requireText(request.getCourseCode(), "courseCode", 30).toUpperCase();
        String courseName = InputValidation.requireText(request.getCourseName(), "courseName", 150);
        InputValidation.requireValue(request.getCredits(), "credits");
        InputValidation.optionalRange(request.getCredits(), "credits", 0, 30);
        if (courseRepository.existsByCourseCodeIgnoreCase(courseCode)) {
            throw new IllegalStateException("A course with code " + courseCode + " already exists");
        }

        Department department = departmentRepository.findById(request.getDepartmentId())
                .orElseThrow(() -> new IllegalArgumentException("Department not found: " + request.getDepartmentId()));

        Course course = new Course();
        course.setDepartment(department);
        course.setCourseCode(courseCode);
        course.setCourseName(courseName);
        course.setDescription(request.getDescription());
        course.setCredits(request.getCredits());
        course = courseRepository.save(course);

        return ResponseEntity.ok("Course created with ID: " + course.getId());
    }

    @PostMapping("/course-sections")
    public ResponseEntity<String> createCourseSection(@RequestBody CourseSectionRequest request) {
        InputValidation.requireValue(request.getCourseId(), "courseId");
        InputValidation.requireValue(request.getSemesterId(), "semesterId");
        String sectionCode = InputValidation.requireText(request.getSectionCode(), "sectionCode", 30);
        InputValidation.optionalRange(request.getCapacity(), "capacity", 1, 10_000);

        Course course = courseRepository.findById(request.getCourseId())
                .orElseThrow(() -> new IllegalArgumentException("Course not found: " + request.getCourseId()));
        Semester semester = semesterRepository.findById(request.getSemesterId())
                .orElseThrow(() -> new IllegalArgumentException("Semester not found: " + request.getSemesterId()));

        CourseSection section = new CourseSection();
        section.setCourse(course);
        section.setSemester(semester);
        section.setSectionCode(sectionCode);
        section.setCapacity(request.getCapacity());
        section.setStatus("ACTIVE");
        section = courseSectionRepository.save(section);

        return ResponseEntity.ok("Course section created with ID: " + section.getId());
    }

    @PostMapping("/assign-teacher")
    @Transactional
    public ResponseEntity<String> assignTeacher(@RequestBody AssignTeacherRequest request) {
        InputValidation.requireValue(request.getTeacherId(), "teacherId");
        InputValidation.requireValue(request.getCourseSectionId(), "courseSectionId");

        Teacher teacher = teacherRepository.findById(request.getTeacherId())
                .orElseThrow(() -> new IllegalArgumentException("Teacher not found: " + request.getTeacherId()));
        CourseSection section = courseSectionRepository.findById(request.getCourseSectionId())
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + request.getCourseSectionId()));

        if (teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(teacher.getId(), section.getId())) {
            throw new IllegalStateException("This teacher is already assigned to this course section");
        }
        List<ScheduleClash> clashes = classScheduleRepository.findAssignmentClashes(teacher.getId(), section.getId());
        if (!clashes.isEmpty()) {
            ScheduleClash c = clashes.get(0);
            throw new IllegalStateException(teacherName(teacher) + " already teaches at that time: this section meets "
                    + slot(c.sectionSchedule()) + ", which overlaps " + slot(c.teacherSchedule())
                    + " (section " + c.teacherSchedule().getCourseSection().getSectionCode() + ")");
        }

        TeacherCourseSection assignment = new TeacherCourseSection();
        assignment.setTeacher(teacher);
        assignment.setCourseSection(section);
        assignment.setRole("PRIMARY");
        teacherCourseSectionRepository.save(assignment);

        return ResponseEntity.ok("Teacher " + teacher.getId() + " assigned to section " + section.getId());
    }

    @PostMapping("/buildings")
    public ResponseEntity<String> createBuilding(@RequestBody BuildingRequest request) {
        String name = InputValidation.requireText(request.getName(), "name", 100);

        Building building = new Building();
        building.setName(name);
        building.setAddress(InputValidation.optionalText(request.getAddress(), "address", 255));
        building = buildingRepository.save(building);
        return ResponseEntity.ok("Building created with ID: " + building.getId());
    }

    @PostMapping("/classrooms")
    public ResponseEntity<String> createClassroom(@RequestBody ClassroomRequest request) {
        InputValidation.requireValue(request.getBuildingId(), "buildingId");
        String roomNumber = InputValidation.requireText(request.getRoomNumber(), "roomNumber", 30);
        InputValidation.optionalRange(request.getCapacity(), "capacity", 1, 10_000);

        Building building = buildingRepository.findById(request.getBuildingId())
                .orElseThrow(() -> new IllegalArgumentException("Building not found: " + request.getBuildingId()));

        Classroom classroom = new Classroom();
        classroom.setBuilding(building);
        classroom.setRoomNumber(roomNumber);
        classroom.setCapacity(request.getCapacity());
        classroom.setRoomType(InputValidation.optionalText(request.getRoomType(), "roomType", 50));
        classroom = classroomRepository.save(classroom);
        return ResponseEntity.ok("Classroom created with ID: " + classroom.getId());
    }

    @PostMapping("/class-schedules")
    @Transactional
    public ResponseEntity<String> createClassSchedule(@RequestBody ClassScheduleRequest request) {
        InputValidation.requireValue(request.getCourseSectionId(), "courseSectionId");
        InputValidation.requireValue(request.getClassroomId(), "classroomId");

        CourseSection courseSection = courseSectionRepository.findByIdForUpdate(request.getCourseSectionId())
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + request.getCourseSectionId()));
        Classroom classroom = classroomRepository.findByIdForUpdate(request.getClassroomId())
                .orElseThrow(() -> new IllegalArgumentException("Classroom not found: " + request.getClassroomId()));

        DayOfWeek day = RequestParsing.parseEnum(DayOfWeek.class, request.getDayOfWeek(), "dayOfWeek");
        LocalTime start = RequestParsing.parseTime(request.getStartTime(), "startTime");
        LocalTime end = RequestParsing.parseTime(request.getEndTime(), "endTime");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("endTime must be after startTime");
        }

        List<ClassSchedule> conflicts = classScheduleRepository.findRoomConflicts(
                classroom.getId(), day.name(), courseSection.getSemester().getId(), start, end);
        if (!conflicts.isEmpty()) {
            ClassSchedule c = conflicts.get(0);
            throw new IllegalStateException("Room " + classroom.getRoomNumber() + " is already booked on " + day
                    + " " + c.getStartTime() + "-" + c.getEndTime()
                    + " (schedule " + c.getId() + ", section " + c.getCourseSection().getSectionCode() + ")");
        }

        List<ClassSchedule> sectionConflicts = classScheduleRepository.findSectionConflicts(
                courseSection.getId(), day.name(), start, end);
        if (!sectionConflicts.isEmpty()) {
            throw new IllegalStateException("Section " + courseSection.getSectionCode()
                    + " already meets at that time: " + slot(sectionConflicts.get(0)));
        }

        List<TeacherScheduleConflict> teacherConflicts = classScheduleRepository.findTeacherConflicts(
                courseSection.getId(), courseSection.getSemester().getId(), day.name(), start, end);
        if (!teacherConflicts.isEmpty()) {
            TeacherScheduleConflict c = teacherConflicts.get(0);
            throw new IllegalStateException(teacherName(c.teacher()) + " already teaches at that time: "
                    + slot(c.existing()) + " (section " + c.existing().getCourseSection().getSectionCode() + ")");
        }

        ClassSchedule schedule = new ClassSchedule();
        schedule.setCourseSection(courseSection);
        schedule.setClassroom(classroom);
        schedule.setDayOfWeek(day.name());
        schedule.setStartTime(start);
        schedule.setEndTime(end);
        schedule = classScheduleRepository.save(schedule);
        return ResponseEntity.ok("Class schedule created with ID: " + schedule.getId());
    }

    private static String slot(ClassSchedule s) {
        return s.getDayOfWeek() + " " + s.getStartTime() + "-" + s.getEndTime();
    }

    private static String teacherName(Teacher t) {
        return t.getUser() == null ? "Teacher " + t.getId()
                : "Teacher " + t.getUser().getFirstName() + " " + t.getUser().getLastName();
    }
}