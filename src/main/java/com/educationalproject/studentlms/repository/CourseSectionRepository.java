package com.educationalproject.studentlms.repository;

import java.util.List;
import com.educationalproject.studentlms.entity.CourseSection;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CourseSectionRepository extends JpaRepository<CourseSection, Integer> {

    /** Loads the section with a row lock, so concurrent enrollments cannot exceed its capacity. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select cs from CourseSection cs where cs.id = :id")
    Optional<CourseSection> findByIdForUpdate(@Param("id") Integer id);

    @Query("""
            select cs from CourseSection cs
            join fetch cs.course c
            join fetch cs.semester s
            where (:semesterId is null or s.id = :semesterId)
              and (:courseId is null or c.id = :courseId)
            order by s.id desc, c.courseCode, cs.sectionCode
            """)
    List<CourseSection> findForAdmin(@Param("semesterId") Integer semesterId, @Param("courseId") Integer courseId);

    boolean existsByCourseId(Integer courseId);

    boolean existsBySemesterId(Integer semesterId);
}
