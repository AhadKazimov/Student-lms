package com.educationalproject.studentlms.service;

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
                               TeacherRepository teacherRepository) {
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
    }

    public List<DepartmentView> departments() {
        return departmentRepository.findAll(Sort.by("code")).stream()
                .map(d -> new DepartmentView(d.getId(), d.getCode(), d.getName()))
                .toList();
    }

    public List<SpecializationView> specializations() {
        return specializationRepository.findAll(Sort.by("name")).stream()
                .map(s -> new SpecializationView(s.getId(), s.getCode(), s.getName(),
                        s.getDepartment().getId(), s.getDepartment().getCode()))
                .toList();
    }

    /** Newest first. */
    public List<SemesterView> semesters() {
        return semesterRepository.findAll(Sort.by(Sort.Direction.DESC, "id")).stream()
                .map(s -> new SemesterView(s.getId(), s.getName(),
                        s.getAcademicYear() == null ? null : s.getAcademicYear().getName(),
                        s.getStartDate(), s.getEndDate(),
                        s.getAcademicYear() == null ? null : s.getAcademicYear().getId()))
                .toList();
    }

    /** Newest first, with how many semesters each has. */
    public List<AcademicYearView> academicYears() {
        Map<Integer, Long> counts = semesterRepository.findAll().stream()
                .filter(s -> s.getAcademicYear() != null)
                .collect(Collectors.groupingBy(s -> s.getAcademicYear().getId(), Collectors.counting()));
        return academicYearRepository.findAll(Sort.by(Sort.Direction.DESC, "startDate", "id")).stream()
                .map(y -> new AcademicYearView(y.getId(), y.getName(), y.getStartDate(), y.getEndDate(),
                        counts.getOrDefault(y.getId(), 0L)))
                .toList();
    }

    /**
     * Every account, optionally only one role (ADMIN, TEACHER, STUDENT) and only those whose name, email or
     * university number contains the query. Sorted by last name.
     */
    public List<UserView> users(String role, String query) {
        User.Role wanted = role == null || role.isBlank() ? null : RequestParsing.parseEnum(User.Role.class, role, "role");
        String q = query == null || query.isBlank() ? null : query.trim();
        List<User> users = userRepository.searchForAdmin(wanted, q);
        if (users.isEmpty()) {
            return List.of();
        }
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

    public List<CourseView> courses() {
        return courseRepository.findAll(Sort.by("courseCode")).stream()
                .map(c -> new CourseView(c.getId(), c.getCourseCode(), c.getCourseName(), c.getDescription(),
                        c.getCredits(), c.getDepartment().getId(), c.getDepartment().getCode()))
                .toList();
    }

    /** Optionally only one semester and/or one course. Includes how many students are actively enrolled. */
    public List<SectionView> sections(Integer semesterId, Integer courseId) {
        List<CourseSection> sections = courseSectionRepository.findForAdmin(semesterId, courseId);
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
                        s.getGradesSubmittedAt()))
                .toList();
    }

    public List<BuildingView> buildings() {
        return buildingRepository.findAll(Sort.by("name")).stream()
                .map(b -> new BuildingView(b.getId(), b.getName(), b.getAddress()))
                .toList();
    }

    /** Optionally only one building. */
    public List<ClassroomView> classrooms(Integer buildingId) {
        return classroomRepository.findAll().stream()
                .filter(c -> buildingId == null || c.getBuilding().getId().equals(buildingId))
                .sorted(Comparator.comparing((com.educationalproject.studentlms.entity.Classroom c) -> c.getBuilding().getName())
                        .thenComparing(c -> c.getRoomNumber()))
                .map(c -> new ClassroomView(c.getId(), c.getBuilding().getId(), c.getBuilding().getName(),
                        c.getRoomNumber(), c.getCapacity(), c.getRoomType()))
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
                        teachers.getOrDefault(c.getCourseSection().getId(), List.of())))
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
