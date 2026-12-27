package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.Notifications;
import com.educationalproject.studentlms.dto.GradeSubmissionViews.GradesSubmitted;
import com.educationalproject.studentlms.dto.TeacherViews.ClassGrade;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AssessmentRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.SubmissionRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.util.InputValidation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

/**
 * The teacher submits a section's final grades, which locks the section; an admin can reopen it with a reason.
 * Students' transcripts and GPAs count only submitted sections, so the GPA is saved at both moments.
 */
@Service
public class GradeSubmissionService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int LISTED = 10;

    private final TeacherAccess teacherAccess;
    private final CourseSectionRepository courseSectionRepository;
    private final AssessmentRepository assessmentRepository;
    private final SubmissionRepository submissionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final GradeCalculationService grades;
    private final TranscriptService transcripts;
    private final AuditService audit;
    private final Clock clock;
    private final Notifications notifications;
    private final ExamRetakeService examRetakes;
    private final PrerequisiteService prerequisites;

    public GradeSubmissionService(TeacherAccess teacherAccess, CourseSectionRepository courseSectionRepository,
                                  AssessmentRepository assessmentRepository, SubmissionRepository submissionRepository,
                                  EnrollmentRepository enrollmentRepository, UserRepository userRepository,
                                  GradeCalculationService grades, TranscriptService transcripts, AuditService audit,
                                  Clock clock, Notifications notifications, ExamRetakeService examRetakes,
                                  PrerequisiteService prerequisites) {
        this.prerequisites = prerequisites;
        this.examRetakes = examRetakes;
        this.notifications = notifications;
        this.teacherAccess = teacherAccess;
        this.courseSectionRepository = courseSectionRepository;
        this.assessmentRepository = assessmentRepository;
        this.submissionRepository = submissionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.userRepository = userRepository;
        this.grades = grades;
        this.transcripts = transcripts;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Calculates and locks the final grades. Refused (409) if the section is already submitted, any handed-in
     * work is still ungraded (the first ones are listed), or the assessment weights do not add up to 100%.
     */
    @Transactional
    public GradesSubmitted submit(String teacherEmail, Integer courseSectionId) {
        teacherAccess.requireTeaches(teacherEmail, courseSectionId);
        CourseSection section = courseSectionRepository.findByIdForUpdate(courseSectionId)
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + courseSectionId));
        section.requireGradesOpen();

        List<Submission> ungraded = submissionRepository.findUngradedInSection(courseSectionId);
        if (!ungraded.isEmpty()) {
            String listed = String.join(", ", ungraded.stream().limit(LISTED)
                    .map(s -> s.getAssessment().getTitle() + " (" + s.getStudent().getUser().getFirstName() + " "
                            + s.getStudent().getUser().getLastName() + ")")
                    .toList());
            throw new IllegalStateException(ungraded.size() + (ungraded.size() == 1 ? " piece" : " pieces")
                    + " of handed-in work " + (ungraded.size() == 1 ? "is" : "are") + " not graded yet: " + listed
                    + (ungraded.size() > LISTED ? " and " + (ungraded.size() - LISTED) + " more" : ""));
        }
        BigDecimal total = assessmentRepository.findByCourseSectionId(courseSectionId).stream()
                .map(Assessment::getWeight).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(HUNDRED) != 0) {
            throw new IllegalStateException("The assessment weights add up to " + total.stripTrailingZeros().toPlainString()
                    + "%; they must add up to 100% before final grades can be submitted");
        }

        List<ClassGrade> classGrades = grades.teacherCalculateAll(teacherEmail, courseSectionId);

        User teacher = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + teacherEmail));
        LocalDateTime now = LocalDateTime.now(clock).withNano(0);
        section.setGradesSubmittedAt(now);
        section.setGradesSubmittedBy(teacher.getId());
        courseSectionRepository.save(section);
        examRetakes.gradesSubmitted(courseSectionId);
        saveGpas(courseSectionId);

        audit.record(event("GRADES_SUBMITTED", "section", courseSectionId).section(courseSectionId)
                .with("students", classGrades.size()));
        String course = courseName(section);
        notifications.sendToStudentsOf(courseSectionId, EmailKind.GRADES_AVAILABLE, "Final grades: " + course,
                "Your teacher has submitted the final grades for " + course + ". You can see yours in your transcript.",
                "/transcript");
        prerequisites.tellStaff(section, enrollmentRepository.findWithStudentsBySectionId(courseSectionId).stream()
                .filter(e -> "ACTIVE".equals(e.getStatus())).map(e -> e.getStudent().getId()).toList());
        return new GradesSubmitted(courseSectionId, now, classGrades);
    }

    /** Unlocks a submitted section so the teacher can change grades and submit again. A reason is required. */
    @Transactional
    public void reopen(Integer courseSectionId, String reason) {
        String why = InputValidation.requireText(reason, "reason", 500);
        CourseSection section = courseSectionRepository.findByIdForUpdate(courseSectionId)
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + courseSectionId));
        if (!section.gradesLocked()) {
            throw new IllegalStateException("Final grades for this section have not been submitted");
        }
        var before = values("gradesSubmittedAt", section.getGradesSubmittedAt().toString(),
                "gradesSubmittedBy", section.getGradesSubmittedBy());
        section.setGradesSubmittedAt(null);
        section.setGradesSubmittedBy(null);
        courseSectionRepository.save(section);
        saveGpas(courseSectionId);

        audit.record(event("GRADES_REOPENED", "section", courseSectionId).section(courseSectionId)
                .reason(why).before(before));
        String course = courseName(section);
        notifications.sendToTeachersOf(courseSectionId, EmailKind.GRADES_REOPENED, "Grades reopened: " + course,
                "An administrator reopened the final grades of " + course + ", so you can change them. Reason given:\n\n    "
                        + why + "\n\nWhen you are done, submit the final grades again.",
                "/sections/" + courseSectionId);
    }

    /** E.g. "CS101 Programming, section A". */
    static String courseName(CourseSection section) {
        return section.getCourse().getCourseCode() + " " + section.getCourse().getCourseName()
                + ", section " + section.getSectionCode();
    }

    /** The section's grades now count (or no longer count): save the GPA of everyone enrolled in it. */
    private void saveGpas(Integer courseSectionId) {
        for (Enrollment e : enrollmentRepository.findWithStudentsBySectionId(courseSectionId)) {
            transcripts.saveGpa(e.getStudent());
        }
    }
}
