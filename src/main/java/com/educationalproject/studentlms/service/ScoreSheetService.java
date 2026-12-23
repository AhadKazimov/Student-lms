package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.dto.GradeSubmissionRequest;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AssessmentRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.SubmissionRepository;
import com.educationalproject.studentlms.util.CsvTable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Scores of one assessment from a teacher's spreadsheet, in two steps. check() reads the file and says what each row
 * would do, saving nothing. save() then stores the scores the teacher saw in that preview, with the version of each
 * piece of work: if a colleague graded one in between, nothing is saved. Every score goes through
 * SubmissionService.grade, so the rules and the audit log are those of grading by hand.
 */
@Service
public class ScoreSheetService {

    static final String NUMBER = "universityNumber";
    static final String SCORE = "score";
    static final String FEEDBACK = "feedback";

    /**
     * NEW: not graded yet. CHANGED: replaces a grade. SAME: already saved. NO_SCORE: the cell is empty.
     * NOT_IN_SECTION: left the section and handed nothing in. PROBLEM: stops the save until fixed.
     */
    public enum Outcome { NEW, CHANGED, SAME, NO_SCORE, NOT_IN_SECTION, PROBLEM }

    /** One row of the file; `message` is set for a PROBLEM. No submissionId with a NEW grade: nothing was handed in. */
    public record SheetRow(long row, String universityNumber, String studentName, Outcome outcome, String message,
                           Integer studentId, Integer submissionId, Integer version, BigDecimal oldScore, BigDecimal score, String feedback) {
    }

    public record SheetCheck(List<SheetRow> rows) {
    }

    public record SaveScores(List<GradeSubmissionRequest> scores) {
    }

    public record Saved(int saved) {
    }

    private final AssessmentRepository assessments;
    private final EnrollmentRepository enrollments;
    private final SubmissionRepository submissions;
    private final SubmissionService grading;
    private final TeacherAccess teacherAccess;

    public ScoreSheetService(AssessmentRepository assessments, EnrollmentRepository enrollments, SubmissionRepository submissions,
                             SubmissionService grading, TeacherAccess teacherAccess) {
        this.assessments = assessments;
        this.enrollments = enrollments;
        this.submissions = submissions;
        this.grading = grading;
        this.teacherAccess = teacherAccess;
    }

    @Transactional(readOnly = true)
    public SheetCheck check(String teacherEmail, Integer assessmentId, byte[] file) {
        Assessment a = own(teacherEmail, assessmentId);
        a.getCourseSection().requireGradesOpen();
        CsvTable table = read(file);

        Map<String, Enrollment> byNumber = new HashMap<>();
        enrollments.findWithStudentsBySectionId(a.getCourseSection().getId()).forEach(e -> {
            String number = e.getStudent().getUser().getUniversityNumber();
            if (number != null) {
                byNumber.put(key(number), e);
            }
        });
        Map<Integer, Submission> work = submissions.findWithStudentsByAssessmentId(assessmentId).stream()
                .collect(Collectors.toMap(s -> s.getStudent().getId(), Function.identity(), (x, y) -> x));

        Map<String, Long> seen = new HashMap<>();
        List<SheetRow> rows = new ArrayList<>();
        for (CsvTable.Row r : table.rows()) {
            rows.add(row(r, a.getMaxPoints(), byNumber, work, seen));
        }
        return new SheetCheck(rows);
    }

    /** All of the scores, or none. */
    @Transactional
    public Saved save(String teacherEmail, Integer assessmentId, SaveScores request) {
        own(teacherEmail, assessmentId);
        if (request.scores() == null || request.scores().isEmpty()) {
            throw new IllegalArgumentException("There are no scores to save");
        }
        var ofAssessment = submissions.findWithStudentsByAssessmentId(assessmentId).stream()
                .map(Submission::getId).collect(Collectors.toSet());
        for (GradeSubmissionRequest score : request.scores()) {
            InputValidation.requireValue(score, "score");
            if (score.getSubmissionId() == null) {
                score.setAssessmentId(assessmentId);
            } else if (!ofAssessment.contains(score.getSubmissionId())) {
                throw new IllegalArgumentException("Submission not found: " + score.getSubmissionId());
            }
            grading.grade(teacherEmail, score);
        }
        return new Saved(request.scores().size());
    }

    private Assessment own(String teacherEmail, Integer assessmentId) {
        Assessment a = assessments.findById(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found: " + assessmentId));
        teacherAccess.requireTeaches(teacherEmail, a.getCourseSection().getId());
        return a;
    }

    /** Other columns are ignored: a teacher's own sheet often has more. */
    private static CsvTable read(byte[] file) {
        if (file == null || file.length == 0) {
            throw new IllegalArgumentException("Choose a CSV file to upload.");
        }
        CsvTable table = CsvTable.read(file);
        for (String column : List.of(NUMBER, SCORE, FEEDBACK)) {
            long times = table.header().stream().filter(h -> CsvTable.key(h).equals(CsvTable.key(column))).count();
            if (times == 0 && !column.equals(FEEDBACK)) {
                throw new IllegalArgumentException("Missing column \"" + column + "\".");
            }
            if (times > 1) {
                throw new IllegalArgumentException("Column \"" + column + "\" appears twice.");
            }
        }
        if (table.rows().isEmpty()) {
            throw new IllegalArgumentException("The file has no rows to import.");
        }
        return table;
    }

    private static SheetRow row(CsvTable.Row r, BigDecimal max, Map<String, Enrollment> byNumber, Map<Integer, Submission> work,
                                Map<String, Long> seen) {
        String number = r.get(NUMBER);
        String text = r.get(SCORE);
        if (number == null) {
            return text == null ? new SheetRow(r.number(), null, null, Outcome.NO_SCORE, null, null, null, null, null, null, null)
                    : problem(r, null, "universityNumber is required");
        }
        Enrollment enrollment = byNumber.get(key(number));
        if (enrollment == null) {
            return problem(r, null, "No student of this section has the number " + number);
        }
        Student student = enrollment.getStudent();
        User u = student.getUser();
        String name = u.getFirstName() + " " + u.getLastName();
        Long earlier = seen.putIfAbsent(key(number), r.number());
        if (earlier != null) {
            return problem(r, name, "The same student is also in row " + earlier);
        }
        if (text == null) {
            return new SheetRow(r.number(), number, name, Outcome.NO_SCORE, null, null, null, null, null, null, null);
        }
        // Excel in Azerbaijani or Russian writes 8,5.
        if (!text.matches("-?\\d{1,9}([.,]\\d{1,9})?")) {
            return problem(r, name, "The score is not a number: " + text);
        }
        BigDecimal score = new BigDecimal(text.replace(',', '.')).setScale(2, RoundingMode.HALF_UP);
        if (score.signum() < 0) {
            return problem(r, name, "score cannot be negative");
        }
        if (max != null && score.compareTo(max) > 0) {
            return problem(r, name, "score cannot exceed the assessment's max points (" + max + ")");
        }
        Submission s = work.get(student.getId());
        if (s == null) {
            // Nothing handed in, as for an exam on paper: the grade stands on its own.
            boolean active = "ACTIVE".equalsIgnoreCase(enrollment.getStatus());
            return new SheetRow(r.number(), number, name, active ? Outcome.NEW : Outcome.NOT_IN_SECTION, null, student.getId(),
                    null, null, null, score, active ? r.get(FEEDBACK) : null);
        }
        // An empty feedback cell keeps what is there: a sheet with only scores must not wipe comments.
        String feedback = r.get(FEEDBACK) == null ? s.getFeedback() : r.get(FEEDBACK);
        boolean graded = "GRADED".equals(s.getStatus()) && s.getScore() != null;
        Outcome outcome = !graded ? Outcome.NEW
                : s.getScore().compareTo(score) == 0 && Objects.equals(s.getFeedback(), feedback) ? Outcome.SAME : Outcome.CHANGED;
        return new SheetRow(r.number(), number, name, outcome, null, student.getId(), s.getId(), s.getVersion(), graded ? s.getScore() : null,
                score, feedback);
    }

    private static SheetRow problem(CsvTable.Row r, String name, String message) {
        return new SheetRow(r.number(), r.get(NUMBER), name, Outcome.PROBLEM, message, null, null, null, null, null, null);
    }

    private static String key(String number) {
        return number.strip().toLowerCase(Locale.ROOT);
    }
}
