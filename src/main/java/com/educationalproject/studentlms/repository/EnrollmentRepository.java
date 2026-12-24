package com.educationalproject.studentlms.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.educationalproject.studentlms.entity.Enrollment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Integer> {

    /** The student's active enrollments in other sections of the same course in the same semester. */
    @Query("""
            select e from Enrollment e
            join fetch e.courseSection sec
            join fetch sec.course
            where e.student.id = :studentId
              and e.status = 'ACTIVE'
              and sec.course.id = :courseId
              and sec.semester.id = :semesterId
              and sec.id <> :sectionId
            """)
    List<Enrollment> findActiveInOtherSectionsOfCourse(@Param("studentId") Integer studentId,
                                                       @Param("courseId") Integer courseId,
                                                       @Param("semesterId") Integer semesterId,
                                                       @Param("sectionId") Integer sectionId);

    /** Active enrollments of this student in sections whose final grades are not submitted yet. */
    @Query("""
            select count(e) from Enrollment e
            where e.student.id = :studentId and e.status = 'ACTIVE' and e.courseSection.gradesSubmittedAt is null
            """)
    long countUnfinishedByStudentId(@Param("studentId") Integer studentId);
    boolean existsByStudentIdAndCourseSectionId(Integer studentId, Integer courseSectionId);
    List<Enrollment> findByStudentId(Integer studentId);

    /** Everyone whose GPA may count this course: they were in a section of it whose final grades are submitted. */
    @Query("""
            select distinct e.student from Enrollment e
            where e.courseSection.course.id = :courseId and e.courseSection.gradesSubmittedAt is not null
            """)
    List<com.educationalproject.studentlms.entity.Student> findStudentsGradedInCourse(@Param("courseId") Integer courseId);

    Optional<Enrollment> findByStudentIdAndCourseSectionId(Integer studentId, Integer courseSectionId);
    /**
     * For a capacity check after locking the section (findByIdForUpdate), call this in a READ COMMITTED
     * transaction. Under MySQL's default REPEATABLE READ, the count would come from the snapshot taken at the
     * transaction's first read, before the lock was granted, and miss enrollments that other requests committed
     * while this one waited. The load test found sections over capacity that way.
     */
    boolean existsByStudentIdAndCourseSectionIdAndStatus(Integer studentId, Integer courseSectionId, String status);

    long countByCourseSectionIdAndStatus(Integer courseSectionId, String status);

    /** [courseSectionId, number of ACTIVE enrollments] for the given sections. */
    @Query("""
            select e.courseSection.id, count(e) from Enrollment e
            where e.courseSection.id in :sectionIds and e.status = 'ACTIVE'
            group by e.courseSection.id
            """)
    List<Object[]> countActiveBySection(@Param("sectionIds") Collection<Integer> sectionIds);

    boolean existsByCourseSectionId(Integer courseSectionId);

    List<Enrollment> findByCourseSectionIdOrderByIdAsc(Integer courseSectionId);

    /** One page of a section's enrollments (every status), by student name. */
    @Query(value = """
            select e from Enrollment e
            join fetch e.student st
            join fetch st.user u
            where e.courseSection.id = :sectionId
            order by u.lastName, u.firstName, e.id
            """, countQuery = "select count(e) from Enrollment e where e.courseSection.id = :sectionId")
    Page<Enrollment> findPageBySection(@Param("sectionId") Integer sectionId, Pageable pageable);

    @Query("""
            select e from Enrollment e join fetch e.student st join fetch st.user
            where e.courseSection.id = :sectionId
            """)
    List<Enrollment> findWithStudentsBySectionId(@Param("sectionId") Integer sectionId);
}
