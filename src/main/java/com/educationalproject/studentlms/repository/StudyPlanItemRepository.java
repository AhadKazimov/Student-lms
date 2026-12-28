package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.StudyPlanItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StudyPlanItemRepository extends JpaRepository<StudyPlanItem, Integer> {

    @Query("""
            select i from StudyPlanItem i
            left join fetch i.course
            left join fetch i.electiveList
            where i.specialization.id = :id
            order by i.studyYear, i.id
            """)
    List<StudyPlanItem> findBySpecialization(@Param("id") Integer specializationId);

    boolean existsBySpecializationIdAndCourseId(Integer specializationId, Integer courseId);

    boolean existsByCourseId(Integer courseId);

    boolean existsByElectiveListId(Integer electiveListId);

    boolean existsBySpecializationId(Integer specializationId);
}
