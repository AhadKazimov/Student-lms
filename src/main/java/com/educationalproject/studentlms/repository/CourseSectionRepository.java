package com.educationalproject.studentlms.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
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

    /**
     * One page of sections, newest semester first. Every filter is optional: teacherId keeps sections that
     * teacher teaches; query matches the course code or name, or "CS101-A".
     */
    @Query(value = """
            select cs from CourseSection cs
            join fetch cs.course c
            join fetch cs.semester s
            where (:semesterId is null or s.id = :semesterId)
              and (:courseId is null or c.id = :courseId)
              and (:teacherId is null or exists (select 1 from TeacherCourseSection t
                                                  where t.courseSection = cs and t.teacher.id = :teacherId))
              and (:query is null
                   or lower(c.courseCode) like lower(concat('%', :query, '%'))
                   or lower(c.courseName) like lower(concat('%', :query, '%'))
                   or lower(concat(c.courseCode, '-', cs.sectionCode)) like lower(concat('%', :query, '%')))
            order by s.startDate desc, s.id desc, c.courseCode, cs.sectionCode, cs.id
            """, countQuery = """
            select count(cs) from CourseSection cs
            join cs.course c
            join cs.semester s
            where (:semesterId is null or s.id = :semesterId)
              and (:courseId is null or c.id = :courseId)
              and (:teacherId is null or exists (select 1 from TeacherCourseSection t
                                                  where t.courseSection = cs and t.teacher.id = :teacherId))
              and (:query is null
                   or lower(c.courseCode) like lower(concat('%', :query, '%'))
                   or lower(c.courseName) like lower(concat('%', :query, '%'))
                   or lower(concat(c.courseCode, '-', cs.sectionCode)) like lower(concat('%', :query, '%')))
            """)
    Page<CourseSection> searchForAdmin(@Param("semesterId") Integer semesterId, @Param("courseId") Integer courseId,
                                       @Param("teacherId") Integer teacherId, @Param("query") String query,
                                       Pageable pageable);

    /** One page of the sections students can enroll in (status ACTIVE); query matches the course code or name. */
    @Query(value = """
            select cs from CourseSection cs
            join fetch cs.course c
            join fetch cs.semester s
            where upper(cs.status) = 'ACTIVE'
              and (:semesterId is null or s.id = :semesterId)
              and (:query is null
                   or lower(c.courseCode) like lower(concat('%', :query, '%'))
                   or lower(c.courseName) like lower(concat('%', :query, '%')))
            order by s.startDate desc, s.id desc, c.courseCode, cs.sectionCode, cs.id
            """, countQuery = """
            select count(cs) from CourseSection cs
            join cs.course c
            join cs.semester s
            where upper(cs.status) = 'ACTIVE'
              and (:semesterId is null or s.id = :semesterId)
              and (:query is null
                   or lower(c.courseCode) like lower(concat('%', :query, '%'))
                   or lower(c.courseName) like lower(concat('%', :query, '%')))
            """)
    Page<CourseSection> searchOpen(@Param("semesterId") Integer semesterId, @Param("query") String query,
                                   Pageable pageable);

    boolean existsByCourseId(Integer courseId);

    boolean existsBySemesterId(Integer semesterId);
}
