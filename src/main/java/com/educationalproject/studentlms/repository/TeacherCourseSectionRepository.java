package com.educationalproject.studentlms.repository;

import java.util.Optional;
import java.util.List;
import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeacherCourseSectionRepository extends JpaRepository<TeacherCourseSection, Integer> {
    boolean existsByTeacherIdAndCourseSectionId(Integer teacherId, Integer courseSectionId);

    @Query("""
            select tcs from TeacherCourseSection tcs
            join fetch tcs.teacher t
            join fetch t.user
            where tcs.courseSection.id in :sectionIds
            order by tcs.id
            """)
    List<TeacherCourseSection> findWithTeachersBySectionIds(@Param("sectionIds") Collection<Integer> sectionIds);

    Optional<TeacherCourseSection> findByTeacherIdAndCourseSectionId(Integer teacherId, Integer courseSectionId);

    List<TeacherCourseSection> findByCourseSectionId(Integer courseSectionId);

    @Query("""
            select tcs from TeacherCourseSection tcs
            join fetch tcs.courseSection sec
            join fetch sec.course
            join fetch sec.semester
            where tcs.teacher.id = :teacherId
            """)
    List<TeacherCourseSection> findWithSectionsByTeacherId(@Param("teacherId") Integer teacherId);
}
