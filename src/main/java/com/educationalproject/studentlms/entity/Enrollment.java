package com.educationalproject.studentlms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "enrollments",
        uniqueConstraints = @UniqueConstraint(columnNames = {"student_id", "course_section_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Enrollment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_section_id", nullable = false)
    private CourseSection courseSection;

    @Column(name = "enrollment_date")
    private LocalDate enrollmentDate;

    @Column(length = 30)
    private String status;

    @Column(name = "final_grade", precision = 5, scale = 2)
    private BigDecimal finalGrade;

    @Column(name = "letter_grade", length = 5)
    private String letterGrade;

    /** When the student and teachers were warned about too many absences; null: not over the limit now. */
    @Column(name = "attendance_warned_at")
    private java.time.LocalDateTime attendanceWarnedAt;

    /** Staff decided that the student may take the course without its prerequisites. */
    @Column(name = "prerequisites_waived", nullable = false)
    private boolean prerequisitesWaived;
}