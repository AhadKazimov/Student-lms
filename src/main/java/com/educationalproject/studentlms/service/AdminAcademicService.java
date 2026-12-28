package com.educationalproject.studentlms.service;

import org.springframework.transaction.annotation.Isolation;
import com.educationalproject.studentlms.dto.AssignTeacherRequest;
import com.educationalproject.studentlms.dto.BuildingRequest;
import com.educationalproject.studentlms.dto.ClassScheduleRequest;
import com.educationalproject.studentlms.dto.ClassroomRequest;
import com.educationalproject.studentlms.dto.CourseRequest;
import com.educationalproject.studentlms.dto.CourseSectionRequest;
import com.educationalproject.studentlms.dto.UpdateSectionRequest;
import com.educationalproject.studentlms.entity.*;
import com.educationalproject.studentlms.repository.*;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.util.RequestParsing;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

/** Courses, sections, teacher assignments, buildings, rooms and the timetable (admin only). */
@Service
public class AdminAcademicService {

    private final CourseRepository courseRepository;
    private final DepartmentRepository departmentRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final SemesterRepository semesterRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;
    private final TeacherRepository teacherRepository;
    private final BuildingRepository buildingRepository;
    private final ClassroomRepository classroomRepository;
    private final ClassScheduleRepository classScheduleRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AssessmentRepository assessmentRepository;
    private final MaterialRepository materialRepository;
    private final AnnouncementRepository announcementRepository;
    private final ExamSubmissionRepository examSubmissionRepository;
    private final TeacherFeedbackRepository teacherFeedbackRepository;
    private final AttendanceRepository attendanceRepository;

    private final AuditService audit;
    private final DropNotice dropNotice;
    private final WaitlistService waitlist;
    private final TranscriptService transcripts;
    private final StudyPlanService studyPlans;

    public AdminAcademicService(CourseRepository courseRepository,
                                DepartmentRepository departmentRepository,
                                CourseSectionRepository courseSectionRepository,
                                SemesterRepository semesterRepository,
                                TeacherCourseSectionRepository teacherCourseSectionRepository,
                                TeacherRepository teacherRepository,
                                BuildingRepository buildingRepository,
                                ClassroomRepository classroomRepository,
                                ClassScheduleRepository classScheduleRepository,
                                EnrollmentRepository enrollmentRepository,
                                AssessmentRepository assessmentRepository,
                                MaterialRepository materialRepository,
                                AnnouncementRepository announcementRepository,
                                ExamSubmissionRepository examSubmissionRepository,
                                TeacherFeedbackRepository teacherFeedbackRepository,
                                AttendanceRepository attendanceRepository,
                                AuditService audit,
                                DropNotice dropNotice,
                                WaitlistService waitlist,
                                TranscriptService transcripts,
                                StudyPlanService studyPlans,
                                com.educationalproject.studentlms.repository.StudentRepository students) {
        this.students = students;
        this.studyPlans = studyPlans;
        this.transcripts = transcripts;
        this.dropNotice = dropNotice;
        this.waitlist = waitlist;
        this.audit = audit;
        this.courseRepository = courseRepository;
        this.departmentRepository = departmentRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.semesterRepository = semesterRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.teacherRepository = teacherRepository;
        this.buildingRepository = buildingRepository;
        this.classroomRepository = classroomRepository;
        this.classScheduleRepository = classScheduleRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.assessmentRepository = assessmentRepository;
        this.materialRepository = materialRepository;
        this.announcementRepository = announcementRepository;
        this.examSubmissionRepository = examSubmissionRepository;
        this.teacherFeedbackRepository = teacherFeedbackRepository;
        this.attendanceRepository = attendanceRepository;
    }

    private final com.educationalproject.studentlms.repository.StudentRepository students;

    @Transactional
    public Integer createCourse(CourseRequest request) {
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
        course.setDescription(InputValidation.optionalText(request.getDescription(), "description", InputValidation.MAX_COMMENT));
        course.setCredits(request.getCredits());
        course = courseRepository.save(course);

        return course.getId();
    }

    @Transactional
    public Integer createCourseSection(CourseSectionRequest request) {
        InputValidation.requireValue(request.getCourseId(), "courseId");
        InputValidation.requireValue(request.getSemesterId(), "semesterId");
        String sectionCode = InputValidation.requireText(request.getSectionCode(), "sectionCode", 30);
        InputValidation.optionalRange(request.getCapacity(), "capacity", 1, 10_000);

        Course course = courseRepository.findById(request.getCourseId())
                .orElseThrow(() -> new IllegalArgumentException("Course not found: " + request.getCourseId()));
        Semester semester = semesterRepository.findById(request.getSemesterId())
                .orElseThrow(() -> new IllegalArgumentException("Semester not found: " + request.getSemesterId()));
        requireNewSectionCode(course, semester, sectionCode);

        CourseSection section = new CourseSection();
        section.setCourse(course);
        section.setSemester(semester);
        section.setSectionCode(sectionCode);
        section.setCapacity(request.getCapacity());
        section.setStatus("ACTIVE");
        section = courseSectionRepository.save(section);

        return section.getId();
    }

    @Transactional
    public Integer assignTeacher(AssignTeacherRequest request) {
        InputValidation.requireValue(request.getTeacherId(), "teacherId");
        InputValidation.requireValue(request.getCourseSectionId(), "courseSectionId");

        Teacher teacher = teacherRepository.findById(request.getTeacherId())
                .orElseThrow(() -> new IllegalArgumentException("Teacher not found: " + request.getTeacherId()));
        if (teacher.getUser().getRole() != com.educationalproject.studentlms.entity.User.Role.TEACHER) {
            throw new IllegalStateException(teacher.getUser().getFirstName() + " " + teacher.getUser().getLastName()
                    + " is no longer a teacher");
        }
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
        audit.record(event("TEACHER_ASSIGNED", "section", section.getId()).section(section.getId())
                .teacher(teacher).with("teacherId", teacher.getId()));

        return teacher.getId();
    }

    @Transactional
    public Integer createBuilding(BuildingRequest request) {
        String name = InputValidation.requireText(request.getName(), "name", 100);
        requireNewBuildingName(name);

        Building building = new Building();
        building.setName(name);
        building.setAddress(InputValidation.optionalText(request.getAddress(), "address", 255));
        building = buildingRepository.save(building);
        return building.getId();
    }

    @Transactional
    public Integer createClassroom(ClassroomRequest request) {
        InputValidation.requireValue(request.getBuildingId(), "buildingId");
        String roomNumber = InputValidation.requireText(request.getRoomNumber(), "roomNumber", 30);
        InputValidation.optionalRange(request.getCapacity(), "capacity", 1, 10_000);

        Building building = buildingRepository.findById(request.getBuildingId())
                .orElseThrow(() -> new IllegalArgumentException("Building not found: " + request.getBuildingId()));
        requireNewRoomNumber(building, roomNumber);

        Classroom classroom = new Classroom();
        classroom.setBuilding(building);
        classroom.setRoomNumber(roomNumber);
        classroom.setCapacity(request.getCapacity());
        classroom.setRoomType(InputValidation.optionalText(request.getRoomType(), "roomType", 50));
        classroom = classroomRepository.save(classroom);
        return classroom.getId();
    }

    private void requireNewSectionCode(Course course, Semester semester, String code) {
        if (courseSectionRepository.existsByCourseIdAndSemesterIdAndSectionCodeIgnoreCase(
                course.getId(), semester.getId(), code)) {
            throw new IllegalStateException("Section " + code + " of " + course.getCourseCode()
                    + " already exists in " + semester.getName() + ".");
        }
    }

    private void requireNewBuildingName(String name) {
        if (buildingRepository.existsByNameIgnoreCase(name)) {
            throw new IllegalStateException("A building named " + name + " already exists");
        }
    }

    private void requireNewRoomNumber(Building building, String roomNumber) {
        if (classroomRepository.existsByBuildingIdAndRoomNumberIgnoreCase(building.getId(), roomNumber)) {
            throw new IllegalStateException("Room " + roomNumber + " already exists in " + building.getName());
        }
    }

    // READ COMMITTED: after waiting for the locks, the clash checks must see classes booked meanwhile.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Integer createClassSchedule(ClassScheduleRequest request) {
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

        checkClashes(courseSection, classroom, day, start, end, null);
        if (!request.isAllowStudentClashes() && !"CANCELLED".equals(courseSection.getStatus())) {
            warnOfStudentClashes(studentsBusyAt(courseSection, day.name(), start, end));
        }

        ClassSchedule schedule = new ClassSchedule();
        schedule.setCourseSection(courseSection);
        schedule.setClassroom(classroom);
        schedule.setDayOfWeek(day.name());
        schedule.setStartTime(start);
        schedule.setEndTime(end);
        schedule = classScheduleRepository.save(schedule);
        return schedule.getId();
    }

    // ===================== edit and delete =====================

    private static final java.util.Set<String> SECTION_STATUSES = java.util.Set.of("ACTIVE", "CLOSED", "CANCELLED");

    /** Same rules as creating; the code must stay unique. Credits changes also change GPAs that use this course. */
    @Transactional
    public void updateCourse(Integer id, CourseRequest request) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Course not found: " + id));
        com.educationalproject.studentlms.util.Versions.check(course.getVersion(), request.getVersion());
        InputValidation.requireValue(request.getDepartmentId(), "departmentId");
        String courseCode = InputValidation.requireText(request.getCourseCode(), "courseCode", 30).toUpperCase();
        String courseName = InputValidation.requireText(request.getCourseName(), "courseName", 150);
        InputValidation.requireValue(request.getCredits(), "credits");
        InputValidation.optionalRange(request.getCredits(), "credits", 0, 30);
        if (courseRepository.existsByCourseCodeIgnoreCaseAndIdNot(courseCode, id)) {
            throw new IllegalStateException("A course with code " + courseCode + " already exists");
        }
        Department department = departmentRepository.findById(request.getDepartmentId())
                .orElseThrow(() -> new IllegalArgumentException("Department not found: " + request.getDepartmentId()));

        var before = values("courseCode", course.getCourseCode(), "courseName", course.getCourseName(),
                "credits", course.getCredits());
        course.setDepartment(department);
        course.setCourseCode(courseCode);
        course.setCourseName(courseName);
        course.setDescription(InputValidation.optionalText(request.getDescription(), "description", InputValidation.MAX_COMMENT));
        course.setCredits(request.getCredits());
        courseRepository.save(course);
        var after = values("courseCode", courseCode, "courseName", courseName, "credits", request.getCredits());
        if (AuditService.differs(before, after)) {
            audit.record(event("COURSE_CHANGED", "course", id).before(before).after(after));
        }
        if (!java.util.Objects.equals(before.get("credits"), request.getCredits())) {
            enrollmentRepository.findStudentsGradedInCourse(id).forEach(transcripts::saveGpa);
        }
    }

    /** Only a course with no sections can be deleted. */
    @Transactional
    public void deleteCourse(Integer id) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Course not found: " + id));
        if (courseSectionRepository.existsByCourseId(id)) {
            throw new IllegalStateException("Course " + course.getCourseCode() + " has sections; delete them first");
        }
        if (studyPlans.usesCourse(id)) {
            throw new IllegalStateException("Course " + course.getCourseCode() + " is in a study plan; take it out of it first");
        }
        var requiring = courseRepository.findCodesRequiring(id);
        if (!requiring.isEmpty()) {
            throw new IllegalStateException("Course " + course.getCourseCode() + " is a prerequisite of "
                    + String.join(", ", requiring) + "; remove it there first");
        }
        audit.record(event("COURSE_DELETED", "course", course.getId())
                .before(values("courseCode", course.getCourseCode(), "courseName", course.getCourseName(),
                        "credits", course.getCredits())));
        courseRepository.delete(course);
    }

    /**
     * Section code, capacity and status. Status: ACTIVE (open for enrollment), CLOSED (no new enrollments)
     * or CANCELLED. Capacity cannot drop below the number of students actively enrolled. A cancelled section gives up
     * its rooms and hours, so it can only come back while they are still free.
     */
    // READ COMMITTED: the enrolled count after the section lock must see enrollments committed meanwhile.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void updateSection(Integer id, UpdateSectionRequest request) {
        CourseSection section = courseSectionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + id));
        com.educationalproject.studentlms.util.Versions.check(section.getVersion(), request.getVersion());
        String sectionCode = InputValidation.requireText(request.getSectionCode(), "sectionCode", 30);
        InputValidation.optionalRange(request.getCapacity(), "capacity", 1, 10_000);
        String status = InputValidation.requireText(request.getStatus(), "status", 30).toUpperCase();
        if (!SECTION_STATUSES.contains(status)) {
            throw new IllegalArgumentException("status must be one of ACTIVE, CLOSED, CANCELLED");
        }
        if (request.getCapacity() != null) {
            long enrolled = enrollmentRepository.countByCourseSectionIdAndStatus(id, "ACTIVE");
            if (request.getCapacity() < enrolled) {
                throw new IllegalStateException("capacity " + request.getCapacity() + " is below the "
                        + enrolled + " students already enrolled");
            }
        }
        if ("CANCELLED".equals(section.getStatus()) && !"CANCELLED".equals(status)) {
            java.util.Set<Integer> busy = new java.util.HashSet<>();
            for (ClassSchedule c : classScheduleRepository.findWithRoomBySectionIds(java.util.List.of(id)).stream()
                    .sorted(java.util.Comparator.comparing((ClassSchedule c) -> c.getClassroom().getId())).toList()) {
                Classroom room = classroomRepository.findByIdForUpdate(c.getClassroom().getId()).orElseThrow();
                checkClashes(section, room, DayOfWeek.valueOf(c.getDayOfWeek()), c.getStartTime(), c.getEndTime(), c.getId());
                busy.addAll(studentsBusyAt(section, c.getDayOfWeek(), c.getStartTime(), c.getEndTime()));
            }
            if (!request.isAllowStudentClashes()) {
                warnOfStudentClashes(busy);
            }
        }
        // Only a new code is checked, so a section that already shares its code can still be edited.
        if (!sectionCode.equalsIgnoreCase(section.getSectionCode())) {
            requireNewSectionCode(section.getCourse(), section.getSemester(), sectionCode);
        }
        var before = values("sectionCode", section.getSectionCode(), "capacity", section.getCapacity(),
                "status", section.getStatus());
        section.setSectionCode(sectionCode);
        section.setCapacity(request.getCapacity());
        section.setStatus(status);
        courseSectionRepository.save(section);
        var after = values("sectionCode", sectionCode, "capacity", request.getCapacity(), "status", status);
        if (AuditService.differs(before, after)) {
            audit.record(event("SECTION_CHANGED", "section", id).section(id).before(before).after(after));
        }
        // More seats, or the section open again: the waitlist goes first.
        waitlist.fillFreeSeats(id);
    }

    /**
     * Only an empty section can be deleted: no enrollments, assessments, materials, announcements, exam papers,
     * feedback or schedules. The database would otherwise delete those with it. Teacher assignments go with it.
     * To stop a section that has students, set its status to CANCELLED instead.
     */
    @Transactional
    public void deleteSection(Integer id) {
        CourseSection section = courseSectionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + id));
        List<String> blockers = new java.util.ArrayList<>();
        if (enrollmentRepository.existsByCourseSectionId(id)) blockers.add("enrollments");
        if (assessmentRepository.existsByCourseSectionId(id)) blockers.add("assessments");
        if (materialRepository.existsByCourseSectionId(id)) blockers.add("materials");
        if (announcementRepository.existsByCourseSectionId(id)) blockers.add("announcements");
        if (examSubmissionRepository.existsByCourseSectionId(id)) blockers.add("exam papers");
        if (teacherFeedbackRepository.existsByCourseSectionId(id)) blockers.add("feedback");
        if (classScheduleRepository.existsByCourseSectionId(id)) blockers.add("class schedules");
        if (!blockers.isEmpty()) {
            throw new IllegalStateException("Section " + section.getSectionCode() + " has "
                    + String.join(", ", blockers) + "; it cannot be deleted. Set its status to CANCELLED instead");
        }
        teacherCourseSectionRepository.deleteAll(teacherCourseSectionRepository.findByCourseSectionId(id));
        audit.record(event("SECTION_DELETED", "section", id).section(id)
                .before(values("sectionCode", section.getSectionCode(),
                        "course", section.getCourse() == null ? null : section.getCourse().getCourseCode(),
                        "semester", section.getSemester() == null ? null : section.getSemester().getName())));
        courseSectionRepository.delete(section);
    }

    /** Removes a teacher from a section. Their materials and assessments stay with the section. */
    @Transactional
    public void unassignTeacher(Integer sectionId, Integer teacherId) {
        TeacherCourseSection assignment = teacherCourseSectionRepository.findByTeacherIdAndCourseSectionId(teacherId, sectionId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Teacher " + teacherId + " is not assigned to section " + sectionId));
        teacherCourseSectionRepository.delete(assignment);
        audit.record(event("TEACHER_UNASSIGNED", "section", sectionId).section(sectionId)
                .teacher(assignment.getTeacher()).with("teacherId", teacherId));
    }

    @Transactional
    public void updateBuilding(Integer id, BuildingRequest request) {
        Building building = buildingRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Building not found: " + id));
        com.educationalproject.studentlms.util.Versions.check(building.getVersion(), request.getVersion());
        String name = InputValidation.requireText(request.getName(), "name", 100);
        if (!name.equalsIgnoreCase(building.getName())) {
            requireNewBuildingName(name);
        }
        building.setName(name);
        building.setAddress(InputValidation.optionalText(request.getAddress(), "address", 255));
        buildingRepository.save(building);
    }

    @Transactional
    public void deleteBuilding(Integer id) {
        Building building = buildingRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Building not found: " + id));
        if (classroomRepository.existsByBuildingId(id)) {
            throw new IllegalStateException("Building " + building.getName() + " has classrooms; delete them first");
        }
        audit.record(event("BUILDING_DELETED", "building", building.getId()).before(values("name", building.getName())));
        buildingRepository.delete(building);
    }

    /** Room number, capacity and type; the building cannot change. */
    @Transactional
    public void updateClassroom(Integer id, ClassroomRequest request) {
        Classroom classroom = classroomRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Classroom not found: " + id));
        com.educationalproject.studentlms.util.Versions.check(classroom.getVersion(), request.getVersion());
        if (request.getBuildingId() != null && !request.getBuildingId().equals(classroom.getBuilding().getId())) {
            throw new IllegalArgumentException("buildingId cannot be changed; create a new classroom instead");
        }
        String roomNumber = InputValidation.requireText(request.getRoomNumber(), "roomNumber", 30);
        if (!roomNumber.equalsIgnoreCase(classroom.getRoomNumber())) {
            requireNewRoomNumber(classroom.getBuilding(), roomNumber);
        }
        classroom.setRoomNumber(roomNumber);
        InputValidation.optionalRange(request.getCapacity(), "capacity", 1, 10_000);
        classroom.setCapacity(request.getCapacity());
        classroom.setRoomType(InputValidation.optionalText(request.getRoomType(), "roomType", 50));
        classroomRepository.save(classroom);
    }

    @Transactional
    public void deleteClassroom(Integer id) {
        Classroom classroom = classroomRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Classroom not found: " + id));
        if (classScheduleRepository.existsByClassroomId(id)) {
            throw new IllegalStateException("Room " + classroom.getRoomNumber() + " is used in the timetable; "
                    + "move or delete those classes first");
        }
        audit.record(event("ROOM_DELETED", "classroom", classroom.getId())
                .before(values("building", classroom.getBuilding().getName(), "roomNumber", classroom.getRoomNumber(),
                        "capacity", classroom.getCapacity())));
        classroomRepository.delete(classroom);
    }

    /**
     * Moves a class to another room, day or time, with the same clash checks as creating one.
     * The section cannot change. Once attendance has been taken, the day cannot change either,
     * because those records are dated on the old day; create a new schedule instead.
     */
    // READ COMMITTED: after waiting for the locks, the clash checks must see classes booked meanwhile.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void updateClassSchedule(Integer id, ClassScheduleRequest request) {
        ClassSchedule schedule = classScheduleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Class schedule not found: " + id));
        com.educationalproject.studentlms.util.Versions.check(schedule.getVersion(), request.getVersion());
        if (request.getCourseSectionId() != null
                && !request.getCourseSectionId().equals(schedule.getCourseSection().getId())) {
            throw new IllegalArgumentException("courseSectionId cannot be changed; create a new schedule instead");
        }
        InputValidation.requireValue(request.getClassroomId(), "classroomId");
        CourseSection section = courseSectionRepository.findByIdForUpdate(schedule.getCourseSection().getId())
                .orElseThrow(() -> new IllegalArgumentException("Course section not found"));
        Classroom classroom = classroomRepository.findByIdForUpdate(request.getClassroomId())
                .orElseThrow(() -> new IllegalArgumentException("Classroom not found: " + request.getClassroomId()));

        DayOfWeek day = RequestParsing.parseEnum(DayOfWeek.class, request.getDayOfWeek(), "dayOfWeek");
        LocalTime start = RequestParsing.parseTime(request.getStartTime(), "startTime");
        LocalTime end = RequestParsing.parseTime(request.getEndTime(), "endTime");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("endTime must be after startTime");
        }
        if (!day.name().equals(schedule.getDayOfWeek()) && attendanceRepository.existsByScheduleId(id)) {
            throw new IllegalStateException("Attendance has already been taken for this class on "
                    + schedule.getDayOfWeek() + "; the day cannot change. Create a new schedule instead");
        }
        checkClashes(section, classroom, day, start, end, id);
        // Another room at the same time changes nothing for the students.
        boolean moved = !day.name().equals(schedule.getDayOfWeek()) || !start.equals(schedule.getStartTime())
                || !end.equals(schedule.getEndTime());
        if (moved && !request.isAllowStudentClashes() && !"CANCELLED".equals(section.getStatus())) {
            warnOfStudentClashes(studentsBusyAt(section, day.name(), start, end));
        }

        schedule.setClassroom(classroom);
        schedule.setDayOfWeek(day.name());
        schedule.setStartTime(start);
        schedule.setEndTime(end);
        classScheduleRepository.save(schedule);
    }

    /** Only a class with no attendance records can be deleted. */
    @Transactional
    public void deleteClassSchedule(Integer id) {
        ClassSchedule schedule = classScheduleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Class schedule not found: " + id));
        if (attendanceRepository.existsByScheduleId(id)) {
            throw new IllegalStateException("This class has attendance records; it cannot be deleted");
        }
        audit.record(event("CLASS_TIME_DELETED", "class_schedule", schedule.getId())
                .section(schedule.getCourseSection().getId())
                .before(values("dayOfWeek", schedule.getDayOfWeek(), "startTime", String.valueOf(schedule.getStartTime()),
                        "endTime", String.valueOf(schedule.getEndTime()),
                        "classroomId", schedule.getClassroom() == null ? null : schedule.getClassroom().getId())));
        classScheduleRepository.delete(schedule);
    }

    // ===================== enrollments =====================

    @Transactional(readOnly = true)
    /** One page of a section's enrollments (every status), by student name. */
    public com.educationalproject.studentlms.dto.PageView<com.educationalproject.studentlms.dto.AdminViews.EnrollmentView>
            sectionEnrollments(Integer sectionId, Integer page, Integer size) {
        if (!courseSectionRepository.existsById(sectionId)) {
            throw new IllegalArgumentException("Course section not found: " + sectionId);
        }
        return com.educationalproject.studentlms.dto.PageView.of(enrollmentRepository.findPageBySection(sectionId,
                com.educationalproject.studentlms.util.Paging.of(page, size)), list -> list.stream()
                .map(e -> {
                    User u = e.getStudent().getUser();
                    return new com.educationalproject.studentlms.dto.AdminViews.EnrollmentView(
                            e.getId(), e.getStudent().getId(), u.getId(), u.getFirstName() + " " + u.getLastName(),
                            u.getEmail(), e.getStatus(), e.getEnrollmentDate(), e.getFinalGrade(), e.getLetterGrade());
                })
                .toList());
    }

    /** Takes a student out of a section. Grades, submissions and attendance are kept. */
    // READ COMMITTED: once the section is locked, its seats and waitlist must be read as others left them.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void dropEnrollment(Integer enrollmentId) {
        Enrollment e = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new IllegalArgumentException("Enrollment not found: " + enrollmentId));
        if (!"ACTIVE".equals(e.getStatus())) {
            throw new IllegalStateException("Only an ACTIVE enrollment can be dropped; this one is " + e.getStatus());
        }
        e.getCourseSection().requireGradesOpen();
        e.setStatus("DROPPED");
        enrollmentRepository.save(e);
        audit.record(event("ENROLLMENT_DROPPED", "enrollment", e.getId()).section(e.getCourseSection().getId())
                .student(e.getStudent())
                .before(values("status", "ACTIVE")).after(values("status", "DROPPED")));
        dropNotice.studentLeft(e, false);
        waitlist.fillFreeSeats(e.getCourseSection().getId());
    }

    /**
     * Puts a dropped student back, if the section still has room. The credit limit, prerequisites and the rule against
     * repeating a passed course are a warning, as when staff enroll someone: anyway reinstates regardless.
     */
    // READ COMMITTED: the capacity check after the section lock must see enrollments committed meanwhile.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reinstateEnrollment(Integer enrollmentId, boolean anyway) {
        Enrollment e = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new IllegalArgumentException("Enrollment not found: " + enrollmentId));
        if (!"DROPPED".equals(e.getStatus())) {
            throw new IllegalStateException("Only a DROPPED enrollment can be reinstated; this one is " + e.getStatus());
        }
        CourseSection section = courseSectionRepository.findByIdForUpdate(e.getCourseSection().getId())
                .orElseThrow(() -> new IllegalArgumentException("Course section not found"));
        section.requireGradesOpen();
        if (section.getCapacity() != null
                && enrollmentRepository.countByCourseSectionIdAndStatus(section.getId(), "ACTIVE") >= section.getCapacity()) {
            throw new IllegalStateException("Section " + section.getSectionCode() + " is full");
        }
        students.findByIdForUpdate(e.getStudent().getId());
        EnrollmentRules.requireActive(students, e.getStudent());
        // Since the drop, they may have joined another section of the course, or a class at the same time.
        EnrollmentRules.requireFits(enrollmentRepository, classScheduleRepository, e.getStudent(), section);
        String problem = anyway ? null : EnrollmentRules.limitProblem(enrollmentRepository, e.getStudent(), section);
        if (problem != null) {
            throw new com.educationalproject.studentlms.util.EnrollmentLimitException(problem);
        }
        if (anyway && !EnrollmentRules.missingPrerequisites(enrollmentRepository, e.getStudent(), section).isEmpty()) {
            e.setPrerequisitesWaived(true);
        }
        e.setStatus("ACTIVE");
        enrollmentRepository.save(e);
        audit.record(event("ENROLLMENT_REINSTATED", "enrollment", e.getId()).section(section.getId())
                .student(e.getStudent())
                .before(values("status", "DROPPED")).after(values("status", "ACTIVE")));
    }

    // ===================== shared =====================

    /** Room, section and teacher clash checks. excludeScheduleId: the class being edited, which cannot clash with itself. */
    private void checkClashes(CourseSection courseSection, Classroom classroom, DayOfWeek day,
                              LocalTime start, LocalTime end, Integer excludeScheduleId) {
        java.util.function.Predicate<ClassSchedule> other =
                c -> excludeScheduleId == null || !excludeScheduleId.equals(c.getId());

        List<ClassSchedule> conflicts = classScheduleRepository.findRoomConflicts(
                classroom.getId(), day.name(), courseSection.getSemester().getId(), start, end)
                .stream().filter(other).toList();
        if (!conflicts.isEmpty()) {
            ClassSchedule c = conflicts.get(0);
            throw new IllegalStateException("Room " + classroom.getRoomNumber() + " is already booked on " + day
                    + " " + c.getStartTime() + "-" + c.getEndTime()
                    + " (schedule " + c.getId() + ", section " + c.getCourseSection().getSectionCode() + ")");
        }

        List<ClassSchedule> sectionConflicts = classScheduleRepository.findSectionConflicts(
                courseSection.getId(), day.name(), start, end)
                .stream().filter(other).toList();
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
    }

    private java.util.List<Integer> studentsBusyAt(CourseSection section, String day, LocalTime start, LocalTime end) {
        return classScheduleRepository.findStudentsBusyAt(section.getId(), section.getSemester().getId(), day, start, end);
    }

    /** Students cannot enroll into a clash themselves; when staff would cause one, they are told first. */
    private static void warnOfStudentClashes(java.util.Collection<Integer> students) {
        if (!students.isEmpty()) {
            throw new com.educationalproject.studentlms.util.StudentClashException(students.size());
        }
    }

    private static String slot(ClassSchedule s) {
        return s.getDayOfWeek() + " " + s.getStartTime() + "-" + s.getEndTime();
    }

    private static String teacherName(Teacher t) {
        return t.getUser() == null ? "Teacher " + t.getId()
                : "Teacher " + t.getUser().getFirstName() + " " + t.getUser().getLastName();
    }
}
