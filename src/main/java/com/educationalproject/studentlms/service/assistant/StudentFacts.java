package com.educationalproject.studentlms.service.assistant;

import com.educationalproject.studentlms.dto.ExamRetakeViews.RetakeView;
import com.educationalproject.studentlms.dto.SectionAttendanceResponse;
import com.educationalproject.studentlms.dto.StudentViews.MyAssessment;
import com.educationalproject.studentlms.dto.StudentViews.MyEnrollment;
import com.educationalproject.studentlms.dto.TranscriptResponse;
import com.educationalproject.studentlms.service.ExamRetakeService;
import com.educationalproject.studentlms.service.StudentCourseService;
import com.educationalproject.studentlms.service.StudentTimetableService;
import com.educationalproject.studentlms.service.TranscriptService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What the assistant is told about the student who asks: courses, scores, absences and exam retakes, read through the
 * same services as the student's own screens, so nothing they could not see themselves. No name, email or number, and
 * no teacher's name or feedback. The sums (points so far, what is still needed to pass) are done here, not by the model.
 */
@Component
public class StudentFacts {

    private static final BigDecimal PASS = BigDecimal.valueOf(60);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final StudentCourseService courses;
    private final StudentTimetableService timetable;
    private final ExamRetakeService retakes;
    private final TranscriptService transcripts;
    private final Clock clock;

    public StudentFacts(StudentCourseService courses, StudentTimetableService timetable, ExamRetakeService retakes,
                        TranscriptService transcripts, Clock clock) {
        this.courses = courses;
        this.timetable = timetable;
        this.retakes = retakes;
        this.transcripts = transcripts;
        this.clock = clock;
    }

    public String of(String email) {
        TranscriptResponse transcript = transcripts.getTranscriptByEmail(email);
        StringBuilder out = new StringBuilder("ABOUT THE STUDENT WHO IS ASKING\n")
                .append("Today: ").append(LocalDate.now(clock)).append('\n')
                .append("Status: ").append(transcript.getStatus()).append('\n')
                .append("GPA: ").append(transcript.getCourses().isEmpty() ? "none yet" : transcript.getCumulativeGpa() + " of 4").append('\n');

        Map<Integer, SectionAttendanceResponse> attendance = timetable.getAttendance(email, null).stream()
                .collect(Collectors.toMap(SectionAttendanceResponse::getCourseSectionId, Function.identity(), (a, b) -> a));
        List<MyEnrollment> active = courses.myEnrollments(email).stream()
                .filter(e -> "ACTIVE".equals(e.status()) && !"CANCELLED".equals(e.sectionStatus())).toList();

        out.append("\nCourses under way (no final grade yet):\n");
        List<MyEnrollment> open = active.stream().filter(e -> !e.gradesSubmitted()).toList();
        if (open.isEmpty()) {
            out.append("none\n");
        }
        for (MyEnrollment e : open) {
            course(out, e);
            grades(out, courses.myAssessments(email, e.courseSectionId()));
            absences(out, attendance.get(e.courseSectionId()));
            if (e.dropUntil() != null) {
                out.append("  Can drop it without staff until ").append(e.dropUntil()).append(e.canDrop() ? "" : " (passed)").append('\n');
            }
        }

        out.append("\nFinished courses:\n");
        List<MyEnrollment> finished = active.stream().filter(e -> e.gradesSubmitted() && e.letterGrade() != null).toList();
        if (finished.isEmpty()) {
            out.append("none\n");
        }
        for (MyEnrollment e : finished) {
            out.append("- ").append(e.courseCode()).append(' ').append(e.courseName()).append(", ").append(e.semester())
                    .append(": ").append(plain(e.finalGrade())).append(" (").append(e.letterGrade()).append(")\n");
        }

        out.append("\nExam retakes:\n");
        List<RetakeView> mine = retakes.mine(email);
        if (mine.isEmpty()) {
            out.append("none\n");
        }
        for (RetakeView r : mine) {
            out.append("- ").append(r.courseCode()).append(' ').append(r.courseName()).append(": ").append(r.examAt())
                    .append(", ").append(r.place());
            if (r.score() != null) {
                out.append(", scored ").append(plain(r.score())).append(" of ").append(plain(r.maxPoints()));
            } else if (r.scoreToPass() != null) {
                out.append(", needs at least ").append(plain(r.scoreToPass())).append(" of ").append(plain(r.maxPoints())).append(" to pass the course");
            }
            out.append('\n');
        }
        return out.toString();
    }

    private static void course(StringBuilder out, MyEnrollment e) {
        out.append("- ").append(e.courseCode()).append(' ').append(e.courseName()).append(", ").append(e.semester())
                .append(", ").append(e.credits()).append(" credits\n");
    }

    /** package-private for tests. */
    static void grades(StringBuilder out, List<MyAssessment> assessments) {
        if (assessments.isEmpty()) {
            out.append("  No assessments yet\n");
            return;
        }
        BigDecimal earned = BigDecimal.ZERO;
        BigDecimal open = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;
        for (MyAssessment a : assessments) {
            BigDecimal weight = a.weight() == null ? BigDecimal.ZERO : a.weight();
            total = total.add(weight);
            BigDecimal score = a.submission() == null ? null : a.submission().score();
            boolean graded = score != null && a.maxPoints() != null && a.maxPoints().signum() > 0;
            out.append("  ").append(a.title()).append(" (").append(a.type()).append(", ").append(plain(weight)).append("% of the grade): ");
            if (graded) {
                earned = earned.add(score.multiply(weight).divide(a.maxPoints(), 4, RoundingMode.HALF_UP));
                out.append("scored ").append(plain(score)).append(" of ").append(plain(a.maxPoints()));
            } else {
                open = open.add(weight);
                out.append(a.submission() == null ? "nothing handed in, not graded" : "handed in, not graded yet");
                if (a.dueDate() != null) {
                    out.append(", due ").append(a.dueDate());
                }
            }
            out.append('\n');
        }
        out.append("  Points earned so far: ").append(rounded(earned)).append("; not graded yet: ").append(plain(open)).append("% of the grade\n");
        if (total.compareTo(HUNDRED) != 0) {
            out.append("  The teacher has not set all assessments yet (weights add up to ").append(plain(total)).append("%), so what is needed to pass is not known\n");
        } else if (earned.compareTo(PASS) >= 0) {
            out.append("  Already has enough points to pass (60)\n");
        } else {
            BigDecimal missing = PASS.subtract(earned);
            if (missing.compareTo(open) > 0) {
                out.append("  Cannot reach 60 points any more, even with full marks in the rest\n");
            } else {
                out.append("  Needs on average at least ")
                        .append(plain(missing.multiply(HUNDRED).divide(open, 1, RoundingMode.CEILING)))
                        .append("% in the work not graded yet to pass\n");
            }
        }
    }

    private static void absences(StringBuilder out, SectionAttendanceResponse a) {
        if (a == null || a.getTotal() == 0) {
            out.append("  Attendance: no classes marked yet\n");
            return;
        }
        out.append("  Attendance: ").append(a.getTotal()).append(" classes marked: ").append(a.getPresent()).append(" present, ")
                .append(a.getLate()).append(" late, ").append(a.getExcused()).append(" excused, ").append(a.getAbsent()).append(" absent")
                .append(a.isOverAbsenceLimit() ? " (at or over the absence limit: warned)" : "").append('\n');
    }

    private static String rounded(BigDecimal n) {
        return plain(n.setScale(1, RoundingMode.HALF_UP));
    }

    private static String plain(BigDecimal n) {
        return n == null ? "?" : n.signum() == 0 ? "0" : n.stripTrailingZeros().toPlainString();
    }
}
