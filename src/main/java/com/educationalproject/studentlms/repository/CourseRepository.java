package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Course;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CourseRepository extends JpaRepository<Course, Integer> {

    boolean existsByCourseCodeIgnoreCase(String courseCode);

    boolean existsByCourseCodeIgnoreCaseAndIdNot(String courseCode, Integer id);

    /** query (optional) matches the course code or name, case-insensitive. */
    @Query(value = """
            select c from Course c join fetch c.department
            where :query is null
               or lower(c.courseCode) like lower(concat('%', :query, '%'))
               or lower(c.courseName) like lower(concat('%', :query, '%'))
            order by c.courseCode, c.id
            """, countQuery = """
            select count(c) from Course c
            where :query is null
               or lower(c.courseCode) like lower(concat('%', :query, '%'))
               or lower(c.courseName) like lower(concat('%', :query, '%'))
            """)
    Page<Course> searchForAdmin(@Param("query") String query, Pageable pageable);
}
