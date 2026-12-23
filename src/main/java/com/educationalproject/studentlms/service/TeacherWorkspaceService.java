package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.FileRef;
import com.educationalproject.studentlms.dto.TeacherViews.AssessmentSubmissions;
import com.educationalproject.studentlms.dto.TeacherViews.AssessmentSummary;
import com.educationalproject.studentlms.dto.TeacherViews.AttendanceRow;
import com.educationalproject.studentlms.dto.TeacherViews.ClassMeeting;
import com.educationalproject.studentlms.dto.TeacherViews.ClassSlot;
import com.educationalproject.studentlms.dto.TeacherViews.MyRatings;
import com.educationalproject.studentlms.dto.TeacherViews.MySection;
import com.educationalproject.studentlms.dto.TeacherViews.Rating;
import com.educationalproject.studentlms.dto.TeacherViews.SectionAssessments;
import com.educationalproject.studentlms.dto.TeacherViews.Student;
import com.educationalproject.studentlms.dto.TeacherViews.SubmissionRow;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.Attendance;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.entity.TeacherFeedback;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AssessmentRepository;
import com.educationalproject.studentlms.repository.AttendanceRepository;
import com.educationalproject.studentlms.repository.ClassScheduleRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.SubmissionRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherFeedbackRepository;
import com.educationalproject.studentlms.util.RequestParsing;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** What a teacher sees: their sections, students, work to grade, attendance lists and ratings. */
@Service
@Transactional(readOnly = true)
public class TeacherWorkspaceService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final Comparator<Student> BY_STATUS_AND_NAME = Comparator
            .comparing((Student s) -> !"ACTIVE".equalsIgnoreCase(s.status()))
            .thenComparing(Student::lastName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(Student::firstName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));

    /** The order of every list of students: last name, then first name. */
    private static final Comparator<Enrollment> BY_NAME = Comparator
            .comparing((Enrollment e) -> e.getStudent().getUser().getLastName(), Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(e -> e.getStudent().getUser().getFirstName(), Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));

    private final TeacherAccess teacherAccess;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;
    private final ClassScheduleRepository classScheduleRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AssessmentRepository assessmentRepository;
    private final SubmissionRepository submissionRepository;
    private final AttendanceRepository attendanceRepository;
    private final AttendanceWarning warning;
    private final TeacherFeedbackRepository teacherFeedbackRepository;

    private final StoredFileService storedFiles;

    public TeacherWorkspaceService(TeacherAccess teacherAccess,
                                   TeacherCourseSectionRepository teacherCourseSectionRepository,
                                   ClassScheduleRepository classScheduleRepository,
                                   EnrollmentRepository enrollmentRepository,
                                   AssessmentRepository assessmentRepository,
                                   SubmissionRepository submissionRepository,
                                   AttendanceRepository attendanceRepository,
                                   AttendanceWarning warning,
                                   TeacherFeedbackRepository teacherFeedbackRepository,
                                   StoredFileService storedFiles) {
        this.storedFiles = storedFiles;
        this.teacherAccess = teacherAccess;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.classScheduleRepository = classScheduleRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.assessmentRepository = assessmentRepository;
        this.submissionRepository = submissionRepository;
        this.attendanceRepository = attendanceRepository;
        this.warning = warning;
        this.teacherFeedbackRepository = teacherFeedbackRepository;
    }

    /** The teacher's sections, newest semester first, then by course code. */
    public List<MySection> mySections(String email) {
        Teacher teacher = teacherAccess.currentTeacher(email);
        List<TeacherCourseSection> assignments = teacherCourseSectionRepository.findWithSectionsByTeacherId(teacher.getId());
        if (assignments.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = assignments.stream().map(a -> a.getCourseSection().getId()).toList();
        Map<Integer, Long> active = enrollmentRepository.countActiveBySection(ids).stream()
                .collect(Collectors.toMap(r -> (Integer) r[0], r -> (Long) r[1]));
        Map<Integer, List<ClassSlot>> classes = classScheduleRepository.findWithRoomBySectionIds(ids).stream()
                .sorted(Comparator.comparing((ClassSchedule c) -> dayOrder(c.getDayOfWeek()))
                        .thenComparing(ClassSchedule::getStartTime))
                .collect(Collectors.groupingBy(c -> c.getCourseSection().getId(),
                        Collectors.mapping(c -> new ClassSlot(c.getId(), c.getDayOfWeek(), c.getStartTime(),
                                c.getEndTime(), c.getClassroom().getBuilding().getName(),
                                c.getClassroom().getRoomNumber()), Collectors.toList())));

        return assignments.stream()
                .sorted(Comparator.comparing((TeacherCourseSection a) -> a.getCourseSection().getSemester().getId(),
                                Comparator.reverseOrder())
                        .thenComparing(a -> a.getCourseSection().getCourse().getCourseCode())
                        .thenComparing(a -> a.getCourseSection().getSectionCode()))
                .map(a -> {
                    CourseSection s = a.getCourseSection();
                    return new MySection(s.getId(), s.getCourse().getCourseCode(), s.getCourse().getCourseName(),
                            s.getCourse().getCredits(), s.getSectionCode(), s.getSemester().getId(),
                            s.getSemester().getName(), s.getSemester().getStartDate(), s.getSemester().getEndDate(),
                            s.getStatus(), a.getRole(), s.getCapacity(), active.getOrDefault(s.getId(), 0L),
                            classes.getOrDefault(s.getId(), List.of()), s.getGradesSubmittedAt());
                })
                .toList();
    }

    /** Everyone enrolled in the section, active students first, then by name. */
    public List<Student> students(String email, Integer courseSectionId) {
        teacherAccess.requireTeaches(email, courseSectionId);
        List<Enrollment> enrollments = enrollmentRepository.findWithStudentsBySectionId(courseSectionId);
        Map<Integer, AttendanceWarning.Absences> absences = warning.of(enrollments.stream().map(Enrollment::getId).toList());
        Map<Integer, List<Submission>> graded = submissionRepository.findGradedInSection(courseSectionId).stream()
                .collect(Collectors.groupingBy(s -> s.getStudent().getId()));
        return enrollments.stream()
                .map(e -> toStudent(e, absences.getOrDefault(e.getId(), new AttendanceWarning.Absences(0, 0, false)),
                        GradeCalculationService.soFar(graded.getOrDefault(e.getStudent().getId(), List.of()))))
                .sorted(BY_STATUS_AND_NAME)
                .toList();
    }

    /** The section's assessments, soonest due first, with submission counts and the weight still free. */
    public SectionAssessments assessments(String email, Integer courseSectionId) {
        teacherAccess.requireTeaches(email, courseSectionId);
        List<Assessment> list = assessmentRepository.findByCourseSectionId(courseSectionId);
        Map<Integer, long[]> counts = submissionRepository.countBySectionAssessments(courseSectionId).stream()
                .collect(Collectors.toMap(r -> (Integer) r[0],
                        r -> new long[] {((Number) r[1]).longValue(), ((Number) r[2]).longValue(), ((Number) r[3]).longValue()}));
        BigDecimal total = list.stream().map(Assessment::getWeight).filter(w -> w != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long active = enrollmentRepository.countByCourseSectionIdAndStatus(courseSectionId, "ACTIVE");

        List<AssessmentSummary> summaries = list.stream()
                .sorted(Comparator.comparing(Assessment::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Assessment::getId))
                .map(a -> summary(a, counts.getOrDefault(a.getId(), new long[] {0, 0, 0})))
                .toList();
        return new SectionAssessments(total, HUNDRED.subtract(total).max(BigDecimal.ZERO), active, summaries);
    }

    /**
     * One assessment's work: every active student (with or without a submission), plus anyone else who
     * submitted before leaving the section. Sorted by last name.
     */
    public AssessmentSubmissions submissions(String email, Integer assessmentId) {
        Assessment a = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found: " + assessmentId));
        CourseSection section = a.getCourseSection();
        teacherAccess.requireTeaches(email, section.getId());

        Map<Integer, Submission> byStudent = submissionRepository.findWithStudentsByAssessmentId(assessmentId).stream()
                .collect(Collectors.toMap(s -> s.getStudent().getId(), Function.identity(), (x, y) -> x));
        Map<Integer, List<FileRef>> files = storedFiles.ofSubmissions(byStudent.values().stream().map(Submission::getId).toList());
        List<SubmissionRow> rows = new ArrayList<>();
        long[] counts = new long[3]; // as countBySectionAssessments
        byStudent.values().forEach(s -> {
            if (s.getSubmittedAt() == null) {
                counts[2]++;
            } else {
                counts[0]++;
                counts[1] += "GRADED".equals(s.getStatus()) ? 1 : 0;
            }
        });
        List<Enrollment> enrollments = enrollmentRepository.findWithStudentsBySectionId(section.getId()).stream()
                .sorted(BY_NAME).toList();
        for (Enrollment e : enrollments) {
            Submission s = byStudent.get(e.getStudent().getId());
            if (s == null && !"ACTIVE".equalsIgnoreCase(e.getStatus())) {
                continue;
            }
            rows.add(row(e, s, a, s == null ? List.of() : files.getOrDefault(s.getId(), List.of())));
        }
        AssessmentSummary summary = summary(a, counts);
        return new AssessmentSubmissions(section.getId(), section.getCourse().getCourseCode(),
                section.getSectionCode(), summary, rows);
    }

    /**
     * The attendance list for one class meeting: each active student and their mark, if any.
     * The date must be the class's weekday and inside the semester.
     */
    public ClassMeeting classMeeting(String email, Integer scheduleId, String dateText) {
        if (scheduleId == null) {
            throw new IllegalArgumentException("scheduleId is required");
        }
        LocalDate date = RequestParsing.parseDate(dateText, "date");
        ClassSchedule schedule = classScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new IllegalArgumentException("Schedule not found: " + scheduleId));
        CourseSection section = schedule.getCourseSection();
        teacherAccess.requireTeaches(email, section.getId());
        AttendanceService.checkClassDate(schedule, date);

        Map<Integer, Attendance> marks = attendanceRepository.findForClassMeeting(scheduleId, date).stream()
                .collect(Collectors.toMap(a -> a.getEnrollment().getId(), Function.identity(), (x, y) -> x));
        List<AttendanceRow> rows = enrollmentRepository.findWithStudentsBySectionId(section.getId()).stream()
                .filter(e -> "ACTIVE".equalsIgnoreCase(e.getStatus()))
                .sorted(BY_NAME)
                .map(e -> {
                    Attendance mark = marks.get(e.getId());
                    User u = e.getStudent().getUser();
                    return new AttendanceRow(e.getStudent().getId(), u.getFirstName() + " " + u.getLastName(),
                            u.getUniversityNumber(), mark == null ? null : mark.getStatus().name(),
                            mark == null ? null : mark.getNote());
                })
                .toList();
        return new ClassMeeting(scheduleId, section.getId(), section.getCourse().getCourseCode(),
                section.getSectionCode(), date, schedule.getDayOfWeek(), schedule.getStartTime(),
                schedule.getEndTime(), rows);
    }

    /** The teacher's ratings from students, newest first. Students' names are never included. */
    public MyRatings myRatings(String email) {
        Teacher teacher = teacherAccess.currentTeacher(email);
        List<TeacherFeedback> list = teacherFeedbackRepository.findByTeacherId(teacher.getId());
        List<Rating> ratings = list.stream()
                .sorted(Comparator.comparing(TeacherFeedback::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(f -> new Rating(f.getRating(), f.getComment(), f.getCourseSection().getCourse().getCourseCode(),
                        f.getCourseSection().getSectionCode(), f.getCreatedAt()))
                .toList();
        BigDecimal average = list.isEmpty() ? null : BigDecimal.valueOf(
                        list.stream().mapToInt(TeacherFeedback::getRating).sum())
                .divide(BigDecimal.valueOf(list.size()), 2, RoundingMode.HALF_UP);
        return new MyRatings(average, list.size(), ratings);
    }

    // ---------- helpers ----------

    private static Student toStudent(Enrollment e, AttendanceWarning.Absences a, GradeCalculationService.SoFar soFar) {
        User u = e.getStudent().getUser();
        return new Student(e.getStudent().getId(), e.getId(), u.getFirstName(), u.getLastName(), u.getEmail(),
                u.getUniversityNumber(), e.getStatus(), e.getFinalGrade(), e.getLetterGrade(),
                soFar == null ? null : soFar.percent(), soFar == null ? null : soFar.letter(),
                a.absent(), a.marked(), a.over());
    }

    private static AssessmentSummary summary(Assessment a, long[] counts) {
        return new AssessmentSummary(a.getId(), a.getTitle(), a.getDescription(),
                a.getType() == null ? null : a.getType().name(), a.getMaxPoints(), a.getWeight(), a.getDueDate(),
                counts[0], counts[1], counts[2], a.getVersion());
    }

    private static SubmissionRow row(Enrollment e, Submission s, Assessment a, List<FileRef> files) {
        User u = e.getStudent().getUser();
        String name = u.getFirstName() + " " + u.getLastName();
        if (s == null) {
            return new SubmissionRow(e.getStudent().getId(), name, u.getUniversityNumber(), e.getStatus(),
                    null, null, null, false, null, null, null, null, null, files);
        }
        boolean late = s.getSubmittedAt() != null && a.getDueDate() != null && s.getSubmittedAt().isAfter(a.getDueDate());
        return new SubmissionRow(e.getStudent().getId(), name, u.getUniversityNumber(), e.getStatus(),
                s.getId(), s.getStatus(), s.getSubmittedAt(), late, s.getTextAnswer(), s.getFileUrl(),
                s.getScore(), s.getFeedback(), s.getVersion(), files);
    }

    private static int dayOrder(String day) {
        try {
            return DayOfWeek.valueOf(day).getValue();
        } catch (IllegalArgumentException | NullPointerException e) {
            return 8;
        }
    }
}
