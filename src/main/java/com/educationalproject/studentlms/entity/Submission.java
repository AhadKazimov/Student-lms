package com.educationalproject.studentlms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "submissions",
        uniqueConstraints = @UniqueConstraint(columnNames = {"assessment_id", "student_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Submission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Raised on every change; an edit based on an older version is refused (see Versions). */
    @jakarta.persistence.Version
    private Integer version;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessment_id", nullable = false)
    private Assessment assessment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Column(name = "file_url", length = 500)
    private String fileUrl;

    @Column(name = "text_answer", columnDefinition = "MEDIUMTEXT")
    private String textAnswer;

    /**
     * Set by the app when the student submits or replaces the work (see SubmissionService), so it matches due dates.
     * Null: nothing was handed in through the app; the row holds only the teacher's grade.
     */
    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    private BigDecimal score;

    @Column(columnDefinition = "TEXT")
    private String feedback;

    @Column(length = 30)
    private String status;
}