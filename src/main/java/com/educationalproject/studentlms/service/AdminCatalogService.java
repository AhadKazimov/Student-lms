package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AdminViews.DashboardView;
import com.educationalproject.studentlms.util.Paging;
import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.dto.AdminViews.AcademicYearView;
import com.educationalproject.studentlms.dto.AdminViews.BuildingView;
import com.educationalproject.studentlms.dto.AdminViews.ClassroomView;
import com.educationalproject.studentlms.dto.AdminViews.CourseView;
import com.educationalproject.studentlms.dto.AdminViews.DepartmentView;
import com.educationalproject.studentlms.dto.AdminViews.ScheduleView;
import com.educationalproject.studentlms.dto.AdminViews.SectionView;
import com.educationalproject.studentlms.dto.AdminViews.SemesterView;
import com.educationalproject.studentlms.dto.AdminViews.SpecializationView;
import com.educationalproject.studentlms.dto.AdminViews.UserView;
import com.educationalproject.studentlms.dto.TeacherRef;
import com.educationalproject.studentlms.repository.AcademicYearRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.util.RequestParsing;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.BuildingRepository;
import com.educationalproject.studentlms.repository.ClassScheduleRepository;
import com.educationalproject.studentlms.repository.ClassroomRepository;
import com.educationalproject.studentlms.repository.CourseRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.DepartmentRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.SemesterRepository;
import com.educationalproject.studentlms.repository.SpecializationRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Read-only lists for the admin: what exists, with the ids needed to create and edit things. */
@Service
@Transactional(readOnly = true)
public class AdminCatalogService {

    private final DepartmentRepository departmentRepository;
    private final SpecializationRepository specializationRepository;
    private final SemesterRepository semesterRepository;
    private final CourseRepository courseRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;
    private final BuildingRepository buildingRepository;
    private final ClassroomRepository classroomRepository;
    private final ClassScheduleRepository classScheduleRepository;
    private final AcademicYearRepository academicYearRepository;
    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;
    private final DropDeadline dropDeadline;

    private final GraduationService graduation;

    public AdminCatalogService(DepartmentRepository departmentRepository,
                               SpecializationRepository specializationRepository,
                               SemesterRepository semesterRepository,
                               CourseRepository courseRepository,
                               CourseSectionRepository courseSectionRepository,
                               EnrollmentRepository enrollmentRepository,
                               TeacherCourseSectionRepository teacherCourseSectionRepository,
                               BuildingRepository buildingRepository,
                               ClassroomRepository classroomRepository,
                               ClassScheduleRepository classScheduleRepository,
                               AcademicYearRepository academicYearRepository,
                               UserRepository userRepository,
                               StudentRepository studentRepository,
                               TeacherRepository teacherRepository,
                               DropDeadline dropDeadline,
                               GraduationService graduation) {
        this.graduation = graduation;
        this.departmentRepository = departmentRepository;
        this.specializationRepository = specializationRepository;
        this.semesterRepository = semesterRepository;
        this.courseRepository = courseRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.buildingRepository = buildingRepository;
        this.classroomRepository = classroomRepository;
        this.classScheduleRepository = classScheduleRepository;
        this.academicYearRepository = academicYearRepository;
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
        this.dropDeadline = dropDeadline;
    }

    public List<DepartmentView> departments() {
        return departmentRepository.findAll(Sort.by("code")).stream()
                .map(d -> new DepartmentView(d.getId(), d.getCode(), d.getName(), d.getVersion()))
                .toList();
    }

    public List<SpecializationView> specializations() {
        return specializationRepository.findAll(Sort.by("name")).stream()
                .map(s -> new SpecializationView(s.getId(), s.getCode(), s.getName(),
                        s.getDepartment().getId(), s.getDepartment().getCode(), s.getVersion()))
                .toList();
    }

    /** Newest first. */
    public List<SemesterView> semesters() {
        return semesterRepository.findAll(Sort.by(Sort.Direction.DESC, "id")).stream()
                .map(s -> new SemesterView(s.getId(), s.getName(),
                        s.getAcademicYear() == null ? null : s.getAcademicYear().getName(),
                        s.getStartDate(), s.getEndDate(),
                        s.getAcademicYear() == null ? null : s.getAcademicYear().getId(), s.getVersion(),
                        s.getDropDeadline(), dropDeadline.lastDay(s), s.getCreditLimit()))
                .toList();
    }

    /** Newest first, with how many semesters each has. */
    public List<AcademicYearView> academicYears() {
        Map<Integer, Long> counts = semesterRepository.findAll().stream()
                .filter(s -> s.getAcademicYear() != null)
                .collect(Collectors.groupingBy(s -> s.getAcademicYear().getId(), Collectors.counting()));
        return academicYearRepository.findAll(Sort.by(Sort.Direction.DESC, "startDate", "id")).stream()
                .map(y -> new AcademicYearView(y.getId(), y.getName(), y.getStartDate(), y.getEndDate(),
                        counts.getOrDefault(y.getId(), 0L), y.getVersion()))
                .toList();
    }

    /**
     * Every account, optionally only one role (ADMIN, TEACHER, STUDENT) and only those whose name, email or
     * university number contains the query. Sorted by last name.
     */
    public PageView<UserView> users(String role, String query, Integer page, Integer size) {
        User.Role wanted = role == null || role.isBlank() ? null : RequestParsing.parseEnum(User.Role.class, role, "role");
        return PageView.of(userRepository.searchForAdmin(wanted, Paging.query(query), Paging.of(page, size)),
                this::userViews);
    }

    private List<UserView> userViews(List<User> users) {
        List<Integer> ids = users.stream().map(User::getId).toList();
        Map<Integer, Integer> students = studentRepository.findIdsByUserIds(ids).stream()
                .collect(Collectors.toMap(r -> (Integer) r[0], r -> (Integer) r[1]));
        Map<Integer, Integer> teachers = teacherRepository.findIdsByUserIds(ids).stream()
                .collect(Collectors.toMap(r -> (Integer) r[0], r -> (Integer) r[1]));
        return users.stream()
                .map(u -> new UserView(u.getId(), u.getFirstName(), u.getLastName(), u.getEmail(), u.getRole().name(),
                        !Boolean.FALSE.equals(u.getIsActive()), u.getUniversityNumber(),
                        students.get(u.getId()), teachers.get(u.getId())))
                .toList();
    }

    /** query (optional) matches the course code or name. */
    public PageView<CourseView> courses(String query, Integer page, Integer size) {
        return PageView.of(courseRepository.searchForAdmin(Paging.query(query), Paging.of(page, size)),
                list -> list.stream()
                        .map(c -> new CourseView(c.getId(), c.getCourseCode(), c.getCourseName(), c.getDescription(),
                                c.getCredits(), c.getDepartment().getId(), c.getDepartment().getCode(), c.getVersion(),
                                EnrollmentRules.prerequisiteCodes(c)))
                        .toList());
    }

    /**
     * Every filter is optional: one semester, one course, one teacher's sections, and query (course code or
     * name, or "CS101-A"). Includes how many students are actively enrolled.
     */
    public PageView<SectionView> sections(Integer semesterId, Integer courseId, Integer teacherId, String query,
                                          Integer page, Integer size) {
        return PageView.of(courseSectionRepository.searchForAdmin(semesterId, courseId, teacherId,
                Paging.query(query), Paging.of(page, size)), this::sectionViews);
    }

    public SectionView section(Integer id) {
        CourseSection s = courseSectionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + id));
        return sectionViews(List.of(s)).get(0);
    }

    /**
     * The admin dashboard: active students and teachers, and the sections of one semester (all when none is
     * given) that need attention. The two lists hold at most DASHBOARD_LIST items; the counts say how many
     * there are in all.
     */
    public DashboardView dashboard(Integer semesterId) {
        List<SectionView> live = sectionViews(courseSectionRepository.findForAdmin(semesterId, null).stream()
                .filter(s -> !"CANCELLED".equalsIgnoreCase(s.getStatus()))
                .toList());
        List<SectionView> noTeacher = live.stream().filter(s -> s.teachers().isEmpty()).toList();
        List<SectionView> full = live.stream()
                .filter(s -> s.capacity() != null && s.enrolled() >= s.capacity() * 0.9)
                .toList();
        return new DashboardView(userRepository.countActiveStudents(),
                userRepository.countActiveByRole(User.Role.TEACHER), live.size(),
                noTeacher.stream().limit(DASHBOARD_LIST).toList(), noTeacher.size(),
                full.stream().limit(DASHBOARD_LIST).toList(), full.size(),
                enrollmentRepository.countFailedPrerequisites(), graduation.countReady());
    }

    static final int DASHBOARD_LIST = 10;

    private List<SectionView> sectionViews(List<CourseSection> sections) {
        if (sections.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = sections.stream().map(CourseSection::getId).toList();
        Map<Integer, Long> enrolled = enrollmentRepository.countActiveBySection(ids).stream()
                .collect(Collectors.toMap(r -> (Integer) r[0], r -> (Long) r[1]));
        Map<Integer, List<TeacherRef>> teachers = teachersBySection(ids);

        return sections.stream()
                .map(s -> new SectionView(s.getId(), s.getCourse().getId(), s.getCourse().getCourseCode(),
                        s.getCourse().getCourseName(), s.getSemester().getId(), s.getSemester().getName(),
                        s.getSectionCode(), s.getStatus(), s.getCapacity(),
                        enrolled.getOrDefault(s.getId(), 0L), teachers.getOrDefault(s.getId(), List.of()),
                        s.getGradesSubmittedAt(), s.getVersion()))
                .toList();
    }

    public List<BuildingView> buildings() {
        return buildingRepository.findAll(Sort.by("name")).stream()
                .map(b -> new BuildingView(b.getId(), b.getName(), b.getAddress(), b.getVersion()))
                .toList();
    }

    /** Optionally only one building. */
    public List<ClassroomView> classrooms(Integer buildingId) {
        return classroomRepository.findAll().stream()
                .filter(c -> buildingId == null || c.getBuilding().getId().equals(buildingId))
                .sorted(Comparator.comparing((com.educationalproject.studentlms.entity.Classroom c) -> c.getBuilding().getName())
                        .thenComparing(c -> c.getRoomNumber()))
                .map(c -> new ClassroomView(c.getId(), c.getBuilding().getId(), c.getBuilding().getName(),
                        c.getRoomNumber(), c.getCapacity(), c.getRoomType(), c.getVersion()))
                .toList();
    }

    /** The timetable, Monday to Sunday then by start time; optionally filtered by semester, section and/or room. */
    public List<ScheduleView> schedules(Integer semesterId, Integer sectionId, Integer classroomId) {
        List<ClassSchedule> found = classScheduleRepository.findForAdmin(semesterId, sectionId, classroomId);
        if (found.isEmpty()) {
            return List.of();
        }
        Map<Integer, List<TeacherRef>> teachers = teachersBySection(
                found.stream().map(c -> c.getCourseSection().getId()).distinct().toList());
        return found.stream()
                .sorted(Comparator.comparing((ClassSchedule c) -> dayOrder(c.getDayOfWeek()))
                        .thenComparing(ClassSchedule::getStartTime)
                        .thenComparing(c -> c.getClassroom().getRoomNumber()))
                .map(c -> new ScheduleView(c.getId(), c.getCourseSection().getId(),
                        c.getCourseSection().getCourse().getCourseCode(), c.getCourseSection().getSectionCode(),
                        c.getCourseSection().getSemester().getName(), c.getDayOfWeek(), c.getStartTime(),
                        c.getEndTime(), c.getClassroom().getId(), c.getClassroom().getBuilding().getName(),
                        c.getClassroom().getRoomNumber(),
                        teachers.getOrDefault(c.getCourseSection().getId(), List.of()), c.getVersion()))
                .toList();
    }

    private Map<Integer, List<TeacherRef>> teachersBySection(Collection<Integer> sectionIds) {
        return teacherCourseSectionRepository.findWithTeachersBySectionIds(sectionIds).stream()
                .collect(Collectors.groupingBy(t -> t.getCourseSection().getId(),
                        Collectors.mapping(AdminCatalogService::teacherName, Collectors.toList())));
    }

    private static TeacherRef teacherName(TeacherCourseSection tcs) {
        User u = tcs.getTeacher().getUser();
        return new TeacherRef(tcs.getTeacher().getId(), u.getFirstName() + " " + u.getLastName());
    }

    private static int dayOrder(String day) {
        try {
            return DayOfWeek.valueOf(day).getValue();
        } catch (IllegalArgumentException | NullPointerException e) {
            return 8;
        }
    }
}
