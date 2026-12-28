package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.util.Paging;
import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.dto.StudentViews.ClassTime;
import com.educationalproject.studentlms.dto.StudentViews.MyAssessment;
import com.educationalproject.studentlms.dto.StudentViews.MyEnrollment;
import com.educationalproject.studentlms.dto.StudentViews.MySubmission;
import com.educationalproject.studentlms.dto.FileRef;
import com.educationalproject.studentlms.dto.StudentViews.OpenSection;
import com.educationalproject.studentlms.dto.StudentViews.OpenSemester;
import com.educationalproject.studentlms.dto.TeacherRef;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AssessmentRepository;
import com.educationalproject.studentlms.repository.ClassScheduleRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.SubmissionRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** What a student needs to see their courses, choose sections and find their assessments. */
@Service
@Transactional(readOnly = true)
public class StudentCourseService {


    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;
    private final ClassScheduleRepository classScheduleRepository;
    private final AssessmentRepository assessmentRepository;
    private final SubmissionRepository submissionRepository;
    private final DropDeadline dropDeadline;
    private final WaitlistService waitlist;
    private final com.educationalproject.studentlms.repository.WaitlistRepository waitlistRepository;

    private final StoredFileService storedFiles;
    private final java.time.Clock clock;
    private final StudyPlanService studyPlans;

    public StudentCourseService(UserRepository userRepository,
                                StudentRepository studentRepository,
                                EnrollmentRepository enrollmentRepository,
                                CourseSectionRepository courseSectionRepository,
                                TeacherCourseSectionRepository teacherCourseSectionRepository,
                                ClassScheduleRepository classScheduleRepository,
                                AssessmentRepository assessmentRepository,
                                SubmissionRepository submissionRepository,
                                DropDeadline dropDeadline,
                                WaitlistService waitlist,
                                com.educationalproject.studentlms.repository.WaitlistRepository waitlistRepository,
                                StoredFileService storedFiles,
                                java.time.Clock clock,
                                StudyPlanService studyPlans) {
        this.studyPlans = studyPlans;
        this.clock = clock;
        this.storedFiles = storedFiles;
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.classScheduleRepository = classScheduleRepository;
        this.assessmentRepository = assessmentRepository;
        this.submissionRepository = submissionRepository;
        this.dropDeadline = dropDeadline;
        this.waitlist = waitlist;
        this.waitlistRepository = waitlistRepository;
    }

    /** Every section the student is or was enrolled in, newest semester first, then by course code. */
    public List<MyEnrollment> myEnrollments(String email) {
        return enrollmentsOf(currentStudent(email).getId());
    }

    /** The same list for any student, for admins and registrars. */
    public List<MyEnrollment> enrollmentsOf(Integer studentId) {
        List<Enrollment> enrollments = enrollmentRepository.findByStudentId(studentId);
        if (enrollments.isEmpty()) {
            return List.of();
        }
        Map<Integer, List<TeacherRef>> teachers = teachersBySection(
                enrollments.stream().map(e -> e.getCourseSection().getId()).toList());

        return enrollments.stream()
                .sorted(Comparator.comparing((Enrollment e) -> e.getCourseSection().getSemester().getId(),
                                Comparator.reverseOrder())
                        .thenComparing(e -> e.getCourseSection().getCourse().getCourseCode())
                        .thenComparing(e -> e.getCourseSection().getSectionCode()))
                .map(e -> {
                    CourseSection s = e.getCourseSection();
                    return new MyEnrollment(e.getId(), s.getId(), s.getCourse().getCourseCode(),
                            s.getCourse().getCourseName(), s.getCourse().getCredits(), s.getSectionCode(),
                            s.getSemester().getName(), s.getStatus(), e.getStatus(), e.getEnrollmentDate(),
                            // A final grade is only shown once the teacher has submitted it.
                            s.gradesLocked() ? e.getFinalGrade() : null, s.gradesLocked() ? e.getLetterGrade() : null,
                            teachers.getOrDefault(s.getId(), List.of()), s.gradesLocked(),
                            dropDeadline.lastDay(s.getSemester()),
                            "ACTIVE".equals(e.getStatus()) && !s.gradesLocked() && !dropDeadline.passed(s.getSemester()));
                })
                .toList();
    }

    /**
     * ACTIVE sections a student can enroll in, optionally for one semester, with teachers, class times
     * and seats left. Full sections are included (seatsLeft 0) so the screen can show them as full, unless
     * joinable asks for only those the student could join right now. Within a semester, the student's study plan
     * decides the order (see StudyPlanService.Suggestion).
     */
    public PageView<OpenSection> openSections(String email, Integer semesterId, String query, boolean joinable,
                                              Integer page, Integer size) {
        Student student = currentStudent(email);
        List<Enrollment> mine = enrollmentRepository.findByStudentId(student.getId());
        var plan = studyPlans.suggestions(student, mine, courseSectionRepository.findOpenSemesters());
        return PageView.of(courseSectionRepository.searchOpen(semesterId, Paging.query(query),
                        joinable ? student.getId() : null,
                        plan.planned().isEmpty() ? List.of("0") : plan.planned(),
                        StudyPlanService.Suggestions.orNone(plan.repeat()),
                        StudyPlanService.Suggestions.orNone(plan.electives().keySet()),
                        StudyPlanService.Suggestions.orNone(plan.later()), Paging.of(page, size)),
                sections -> openSectionViews(student, sections, mine, plan));
    }

    /** The semesters with open sections, newest first, with the student's credits in each and the year of study they will be in. */
    public List<OpenSemester> openSemesters(String email) {
        Student student = currentStudent(email);
        return courseSectionRepository.findOpenSemesters().stream()
                .map(s -> new OpenSemester(s.getId(), s.getName(), s.getCreditLimit(),
                        enrollmentRepository.sumCredits(student.getId(), s.getId()),
                        com.educationalproject.studentlms.util.StudyYear.on(s.getStartDate(), student.getAdmissionYear())))
                .toList();
    }

    private List<OpenSection> openSectionViews(Student student, List<CourseSection> sections,
                                               List<Enrollment> myEnrollments, StudyPlanService.Suggestions plan) {
        List<Integer> ids = sections.stream().map(CourseSection::getId).toList();
        Map<Integer, Long> enrolled = enrollmentRepository.countActiveBySection(ids).stream()
                .collect(Collectors.toMap(r -> (Integer) r[0], r -> (Long) r[1]));
        Map<Integer, List<TeacherRef>> teachers = teachersBySection(ids);
        Map<Integer, List<ClassTime>> classes = classScheduleRepository.findWithRoomBySectionIds(ids).stream()
                .sorted(Comparator.comparing((ClassSchedule c) -> dayOrder(c.getDayOfWeek()))
                        .thenComparing(ClassSchedule::getStartTime))
                .collect(Collectors.groupingBy(c -> c.getCourseSection().getId(),
                        Collectors.mapping(c -> new ClassTime(c.getDayOfWeek(), c.getStartTime(), c.getEndTime(),
                                c.getClassroom().getBuilding().getName(), c.getClassroom().getRoomNumber()),
                                Collectors.toList())));
        Map<Integer, Long> waiting = ids.isEmpty() ? Map.of() : waitlistRepository.countBySection(ids).stream()
                .collect(Collectors.toMap(r -> (Integer) r[0], r -> (Long) r[1]));
        Map<Integer, Long> myPlaces = waitlist.placesOf(student.getId()).stream()
                .collect(Collectors.toMap(WaitlistService.Place::courseSectionId, WaitlistService.Place::position));
        Map<Integer, Long> credits = sections.stream().map(s -> s.getSemester().getId()).distinct()
                .collect(Collectors.toMap(Function.identity(), id -> enrollmentRepository.sumCredits(student.getId(), id)));
        Map<Integer, String> mine = myEnrollments.stream()
                .collect(Collectors.toMap(e -> e.getCourseSection().getId(), Enrollment::getStatus, (a, b) -> a));
        // One section per course and semester: where the student already is, by course and semester.
        Map<String, CourseSection> activeByCourse = myEnrollments.stream()
                .filter(e -> "ACTIVE".equals(e.getStatus()))
                .map(Enrollment::getCourseSection)
                .collect(Collectors.toMap(cs -> courseTerm(cs), Function.identity(), (a, b) -> a));

        return sections.stream()
                .map(s -> {
                    long count = enrolled.getOrDefault(s.getId(), 0L);
                    Integer seatsLeft = s.getCapacity() == null ? null : (int) Math.max(0, s.getCapacity() - count);
                    return new OpenSection(s.getId(), s.getCourse().getCourseCode(), s.getCourse().getCourseName(),
                            s.getCourse().getCredits(), s.getCourse().getDescription(), s.getSectionCode(),
                            s.getSemester().getId(), s.getSemester().getName(), s.getCapacity(), count, seatsLeft,
                            mine.get(s.getId()), teachers.getOrDefault(s.getId(), List.of()),
                            classes.getOrDefault(s.getId(), List.of()), dropDeadline.lastDay(s.getSemester()),
                            waiting.getOrDefault(s.getId(), 0L), myPlaces.get(s.getId()),
                            otherSection(activeByCourse.get(courseTerm(s)), s),
                            plan.of(s), plan.electives().get(s.getCourse().getId()),
                            lastGrade(plan, s), !EnrollmentRules.NO_REPEAT.contains(String.valueOf(lastGrade(plan, s))),
                            s.getSemester().getCreditLimit() != null && !"ACTIVE".equals(mine.get(s.getId()))
                                    && credits.get(s.getSemester().getId())
                                    + (s.getCourse().getCredits() == null ? 0 : s.getCourse().getCredits())
                                    > s.getSemester().getCreditLimit(),
                            s.getCourse().getPrerequisites().stream()
                                    .sorted(Comparator.comparing(com.educationalproject.studentlms.entity.Course::getCourseCode))
                                    .map(p -> new com.educationalproject.studentlms.dto.StudentViews.Prerequisite(
                                            p.getCourseCode(), p.getCourseName(), EnrollmentRules.meets(myEnrollments, p, s.getSemester())))
                                    .toList());
                })
                .toList();
    }

    private static String lastGrade(StudyPlanService.Suggestions plan, CourseSection s) {
        var standing = plan.standings().get(s.getCourse().getId());
        return standing == null ? null : standing.letter();
    }

    private static String courseTerm(CourseSection s) {
        return s.getCourse().getId() + "/" + s.getSemester().getId();
    }

    private static String otherSection(CourseSection mine, CourseSection s) {
        return mine == null || mine.getId().equals(s.getId()) ? null : mine.getSectionCode();
    }

    /**
     * The section's assessments, soonest due first (no due date last), each with the student's own
     * submission if there is one. The student must be (or have been) enrolled in the section.
     */
    public List<MyAssessment> myAssessments(String email, Integer courseSectionId) {
        Student student = currentStudent(email);
        Enrollment enrollment = enrollmentRepository.findByStudentIdAndCourseSectionId(student.getId(), courseSectionId)
                .orElseThrow(() -> new SecurityException("You are not enrolled in this course section"));
        boolean open = "ACTIVE".equals(enrollment.getStatus()) && !enrollment.getCourseSection().gradesLocked();
        Map<Integer, Submission> submissions = submissionRepository
                .findByStudentInSection(student.getId(), courseSectionId).stream()
                .collect(Collectors.toMap(s -> s.getAssessment().getId(), Function.identity(), (a, b) -> a));

        Map<Integer, List<FileRef>> files = storedFiles.ofSubmissions(submissions.values().stream().map(Submission::getId).toList());

        return assessmentRepository.findByCourseSectionId(courseSectionId).stream()
                .sorted(Comparator.comparing(Assessment::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Assessment::getId))
                .map(a -> new MyAssessment(a.getId(), a.getTitle(), a.getDescription(),
                        a.getType() == null ? null : a.getType().name(), a.getMaxPoints(), a.getWeight(),
                        a.getDueDate(), toSubmission(submissions.get(a.getId()), a.getDueDate(), files, open)))
                .toList();
    }

    // ---------- helpers ----------

    private MySubmission toSubmission(Submission s, LocalDateTime dueDate, Map<Integer, List<FileRef>> files, boolean open) {
        if (s == null) {
            return null;
        }
        boolean late = s.getSubmittedAt() != null && dueDate != null && s.getSubmittedAt().isAfter(dueDate);
        return new MySubmission(s.getId(), s.getStatus(), s.getSubmittedAt(), late, s.getScore(), s.getFeedback(),
                s.getFileUrl(), s.getTextAnswer(), files.getOrDefault(s.getId(), List.of()),
                s.getVersion(), open && SubmissionService.replaceable(s, LocalDateTime.now(clock)));
    }

    private Student currentStudent(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        return studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));
    }

    private Map<Integer, List<TeacherRef>> teachersBySection(Collection<Integer> sectionIds) {
        return teacherCourseSectionRepository.findWithTeachersBySectionIds(sectionIds).stream()
                .collect(Collectors.groupingBy(t -> t.getCourseSection().getId(),
                        Collectors.mapping(StudentCourseService::teacherRef, Collectors.toList())));
    }

    static TeacherRef teacherRef(TeacherCourseSection tcs) {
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
