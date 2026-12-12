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
    boolean existsByStudentIdAndCourseSectionId(Integer studentId, Integer courseSectionId);
    List<Enrollment> findByStudentId(Integer studentId);
    Optional<Enrollment> findByStudentIdAndCourseSectionId(Integer studentId, Integer courseSectionId);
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
