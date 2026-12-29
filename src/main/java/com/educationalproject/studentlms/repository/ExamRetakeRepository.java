package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.ExamRetake;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ExamRetakeRepository extends JpaRepository<ExamRetake, Integer> {

    Optional<ExamRetake> findByEnrollmentId(Integer enrollmentId);

    Optional<ExamRetake> findByEnrollmentStudentIdAndEnrollmentCourseSectionId(Integer studentId, Integer courseSectionId);

    boolean existsByAssessmentId(Integer assessmentId);

    /** The student's exam retakes that have no score yet. */
    @Query("select count(r) from ExamRetake r where r.enrollment.student.id = :studentId and r.score is null")
    long countWaitingByStudent(@Param("studentId") Integer studentId);

    /** Null when no retake of this exam has a score. */
    @Query("select max(r.score) from ExamRetake r where r.assessment.id = :assessmentId")
    java.math.BigDecimal findHighestScore(@Param("assessmentId") Integer assessmentId);

    /** A section's retakes, those still to be graded first, then by student name. */
    @Query("""
            select r from ExamRetake r join fetch r.assessment
            join fetch r.enrollment e join fetch e.courseSection cs join fetch cs.course
            join fetch e.student st join fetch st.user u
            where cs.id = :sectionId
            order by case when r.score is null then 0 else 1 end, u.lastName, u.firstName, r.id
            """)
    List<ExamRetake> findBySection(@Param("sectionId") Integer sectionId);

    @Query("""
            select r from ExamRetake r join fetch r.assessment
            join fetch r.enrollment e join fetch e.courseSection cs join fetch cs.course
            join fetch e.student st join fetch st.user
            where st.id = :studentId order by r.examAt, r.id
            """)
    List<ExamRetake> findByStudent(@Param("studentId") Integer studentId);
}
