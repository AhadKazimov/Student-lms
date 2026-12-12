package com.educationalproject.studentlms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Entity
@Table(name = "course_sections")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CourseSection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Raised on every change; an edit based on an older version is refused (see Versions). */
    @jakarta.persistence.Version
    private Integer version;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "semester_id", nullable = false)
    private Semester semester;

    @Column(name = "section_code", nullable = false, length = 30)
    private String sectionCode;

    private Integer capacity;

    @Column(length = 30)
    private String status;

    /** When the teacher submitted the final grades; null while grades are open. Submitted grades are locked. */
    @Column(name = "grades_submitted_at")
    private java.time.LocalDateTime gradesSubmittedAt;

    /** The user id of whoever submitted them. */
    @Column(name = "grades_submitted_by")
    private Integer gradesSubmittedBy;

    /** True once final grades are submitted: grading, attendance, assessments and enrollments are locked. */
    public boolean gradesLocked() {
        return gradesSubmittedAt != null;
    }

    /** Refuses a change to a section whose grades are submitted (409). */
    public void requireGradesOpen() {
        if (gradesLocked()) {
            throw new IllegalStateException("Final grades for this section were submitted on "
                    + gradesSubmittedAt.toLocalDate() + "; it is locked until an admin reopens it");
        }
    }
}