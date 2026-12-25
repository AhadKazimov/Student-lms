package com.educationalproject.studentlms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** A second try at only the final exam of a failed course; at most one per enrollment. */
@Entity
@Table(name = "exam_retakes")
@Getter
@Setter
@NoArgsConstructor
public class ExamRetake {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "enrollment_id", nullable = false, unique = true)
    private Enrollment enrollment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessment_id", nullable = false)
    private Assessment assessment;

    @Column(name = "exam_at", nullable = false)
    private LocalDateTime examAt;

    @Column(nullable = false, length = 100)
    private String place;

    /** Null until the teacher enters it. */
    @Column(precision = 6, scale = 2)
    private BigDecimal score;

    /** The final grade before the retake, filled in with the score. */
    @Column(name = "previous_grade", precision = 5, scale = 2)
    private BigDecimal previousGrade;

    @Column(name = "previous_letter", length = 5)
    private String previousLetter;
}
