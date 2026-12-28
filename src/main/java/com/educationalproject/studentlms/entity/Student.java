package com.educationalproject.studentlms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.math.BigDecimal;

@Entity
@Table(name = "students")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "specialization_id", nullable = false)
    private Specialization specialization;

    @Column(name = "admission_year")
    private Integer admissionYear;

    @Column(name = "graduation_year")
    private Integer graduationYear;

    @Column(name = "current_gpa", precision = 3, scale = 2)
    private BigDecimal currentGpa;

    /** A StudentStatus by name. */
    @Column(length = 30)
    private String status;

    /** The year of study on that date, or null when it is not known or the student no longer studies. */
    public Integer yearOfStudy(java.time.LocalDate date) {
        StudentStatus now = StudentStatus.of(status);
        return now == StudentStatus.GRADUATED || now == StudentStatus.WITHDRAWN ? null
                : com.educationalproject.studentlms.util.StudyYear.on(date, admissionYear);
    }
}