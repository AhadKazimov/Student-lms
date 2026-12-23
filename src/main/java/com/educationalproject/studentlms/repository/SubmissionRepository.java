package com.educationalproject.studentlms.repository;

import java.util.Collection;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.educationalproject.studentlms.entity.Submission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SubmissionRepository extends JpaRepository<Submission, Integer> {

    /** Work handed in by the section's ACTIVE students that has no grade yet, by assessment then student. */
    @Query("""
            select s from Submission s
            join fetch s.assessment a
            join fetch s.student st
            join fetch st.user u
            where a.courseSection.id = :sectionId
              and (s.status is null or s.status <> 'GRADED')
              and exists (select e.id from Enrollment e
                          where e.student = st and e.courseSection.id = :sectionId and e.status = 'ACTIVE')
            order by a.title, u.lastName, u.firstName
            """)
    List<Submission> findUngradedInSection(@Param("sectionId") Integer sectionId);
    boolean existsByAssessmentIdAndStudentId(Integer assessmentId, Integer studentId);
    Optional<Submission> findByAssessmentIdAndStudentId(Integer assessmentId, Integer studentId);

    @Query("""
            select s from Submission s
            where s.student.id = :studentId and s.assessment.courseSection.id = :sectionId
            """)
    List<Submission> findByStudentInSection(@Param("studentId") Integer studentId, @Param("sectionId") Integer sectionId);

    /** Every graded submission in the section that counts towards a grade, with its assessment. */
    @Query("""
            select s from Submission s join fetch s.assessment a
            where a.courseSection.id = :sectionId and s.status = 'GRADED' and s.score is not null
              and a.weight > 0 and a.maxPoints > 0
            """)
    List<Submission> findGradedInSection(@Param("sectionId") Integer sectionId);

    boolean existsByAssessmentId(Integer assessmentId);

    @Query("select max(s.score) from Submission s where s.assessment.id = :assessmentId")
    BigDecimal findHighestScore(@Param("assessmentId") Integer assessmentId);

    /** Rows of [assessmentId, handed in, of those graded, graded with nothing handed in] for the given section. */
    @Query("""
            select s.assessment.id, count(s.submittedAt),
                   sum(case when s.status = 'GRADED' and s.submittedAt is not null then 1 else 0 end),
                   sum(case when s.submittedAt is null then 1 else 0 end)
            from Submission s where s.assessment.courseSection.id = :sectionId
            group by s.assessment.id
            """)
    List<Object[]> countBySectionAssessments(@Param("sectionId") Integer sectionId);

    @Query("select s from Submission s join fetch s.student st join fetch st.user where s.assessment.id = :assessmentId")
    List<Submission> findWithStudentsByAssessmentId(@Param("assessmentId") Integer assessmentId);
}
