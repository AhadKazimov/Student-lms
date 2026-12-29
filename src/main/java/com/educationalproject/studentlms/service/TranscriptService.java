package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.repository.ExamRetakeRepository;
import com.educationalproject.studentlms.entity.ExamRetake;
import com.educationalproject.studentlms.dto.CourseGradeDetail;
import com.educationalproject.studentlms.dto.TranscriptResponse;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class TranscriptService {

    private final EnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final ExamRetakeRepository examRetakeRepository;
    private final String universityName;

    public TranscriptService(EnrollmentRepository enrollmentRepository,
                             StudentRepository studentRepository,
                             UserRepository userRepository,
                             ExamRetakeRepository examRetakeRepository,
                             @org.springframework.beans.factory.annotation.Value("${app.university.name:}") String universityName) {
        this.universityName = universityName;
        this.examRetakeRepository = examRetakeRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public TranscriptResponse getTranscriptByEmail(String studentEmail) {
        User user = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + studentEmail));
        Student student = studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));
        return withStudent(buildTranscript(student), student);
    }

    /** Reading a transcript never writes anything; the GPA is saved when grades are submitted or reopened. */
    @Transactional(readOnly = true)
    public TranscriptResponse getTranscriptById(Integer studentId) {
        Student student = studentRepository.findById(studentId)
                .orElseThrow(() -> new IllegalArgumentException("Student not found: " + studentId));
        return withStudent(buildTranscript(student), student);
    }

    private TranscriptResponse withStudent(TranscriptResponse t, Student student) {
        User user = student.getUser();
        if (user != null) {
            t.setStudentName(user.getFirstName() + " " + user.getLastName());
            t.setUniversityNumber(user.getUniversityNumber());
        }
        if (student.getSpecialization() != null) {
            t.setSpecializationName(student.getSpecialization().getName());
            t.setDepartmentName(student.getSpecialization().getDepartment().getName());
        }
        t.setAdmissionYear(student.getAdmissionYear());
        t.setStatus(com.educationalproject.studentlms.entity.StudentStatus.of(student.getStatus()).name());
        t.setGraduationYear(student.getGraduationYear());
        t.setUniversityName(universityName == null || universityName.isBlank() ? null : universityName.trim());
        return t;
    }

    /** Works out the student's GPA from their submitted grades and saves it on the student. */
    @Transactional
    public void saveGpa(Student student) {
        student.setCurrentGpa(buildTranscript(student).getCumulativeGpa());
        studentRepository.save(student);
    }

    /** By semester, then course code. */
    private static final java.util.Comparator<Enrollment> OLDEST_FIRST = java.util.Comparator
            .comparing((Enrollment e) -> e.getCourseSection().getSemester() == null ? null
                            : e.getCourseSection().getSemester().getStartDate(),
                    java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
            // Two semesters may start on the same day: keep each one's courses together.
            .thenComparing(e -> e.getCourseSection().getSemester() == null ? null
                            : e.getCourseSection().getSemester().getId(),
                    java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
            .thenComparing(e -> e.getCourseSection().getCourse().getCourseCode());

    private TranscriptResponse buildTranscript(Student student) {
        List<Enrollment> enrollments = enrollmentRepository.findByStudentId(student.getId()).stream()
                .sorted(OLDEST_FIRST).toList();

        List<CourseGradeDetail> courses = new ArrayList<>();
        BigDecimal totalGradePoints = BigDecimal.ZERO;
        int totalCredits = 0;

        // A repeated course counts once, with its better grade; of two equal ones, the later.
        Map<String, CourseGradeDetail> best = new HashMap<>();

        Map<Integer, ExamRetake> retakes = new HashMap<>();
        examRetakeRepository.findByStudent(student.getId()).stream().filter(r -> r.getScore() != null)
                .forEach(r -> retakes.put(r.getEnrollment().getId(), r));

        for (Enrollment enrollment : enrollments) {
            // Only final grades the teacher has submitted count, and not for a course the student dropped.
            if (enrollment.getFinalGrade() == null || enrollment.getLetterGrade() == null
                    || !enrollment.getCourseSection().gradesLocked()
                    || "DROPPED".equalsIgnoreCase(enrollment.getStatus())) {
                continue;
            }

            var course = enrollment.getCourseSection().getCourse();
            Integer credits = course.getCredits() != null ? course.getCredits() : 0;

            CourseGradeDetail detail = new CourseGradeDetail();
            detail.setCourseCode(course.getCourseCode());
            detail.setCourseName(course.getCourseName());
            detail.setCredits(credits);
            detail.setSectionCode(enrollment.getCourseSection().getSectionCode());
            detail.setSemester(enrollment.getCourseSection().getSemester() == null ? null
                    : enrollment.getCourseSection().getSemester().getName());
            detail.setFinalGrade(enrollment.getFinalGrade());
            detail.setLetterGrade(enrollment.getLetterGrade());
            ExamRetake retake = retakes.get(enrollment.getId());
            if (retake != null) {
                detail.setGradeBeforeRetake(retake.getPreviousGrade());
                detail.setLetterBeforeRetake(retake.getPreviousLetter());
            }
            courses.add(detail);
            best.merge(course.getCourseCode(), detail,
                    (earlier, later) -> later.getFinalGrade().compareTo(earlier.getFinalGrade()) >= 0 ? later : earlier);
        }

        for (CourseGradeDetail detail : best.values()) {
            detail.setCounted(true);
            BigDecimal gradePoint = letterToGradePoint(detail.getLetterGrade());
            totalGradePoints = totalGradePoints.add(gradePoint.multiply(BigDecimal.valueOf(detail.getCredits())));
            totalCredits += detail.getCredits();
        }

        BigDecimal cumulativeGpa = totalCredits > 0
                ? totalGradePoints.divide(BigDecimal.valueOf(totalCredits), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        TranscriptResponse response = new TranscriptResponse();
        response.setStudentId(student.getId());
        response.setCumulativeGpa(cumulativeGpa);
        response.setTotalCreditsCompleted(totalCredits);
        response.setCourses(courses);
        return response;
    }

    private BigDecimal letterToGradePoint(String letter) {
        return switch (letter) {
            case "A" -> BigDecimal.valueOf(4.0);
            case "B" -> BigDecimal.valueOf(3.0);
            case "C" -> BigDecimal.valueOf(2.0);
            case "D" -> BigDecimal.valueOf(1.0);
            default -> BigDecimal.ZERO;
        };
    }
}