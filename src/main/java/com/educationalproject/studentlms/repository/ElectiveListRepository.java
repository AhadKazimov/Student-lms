package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.ElectiveList;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ElectiveListRepository extends JpaRepository<ElectiveList, Integer> {

    @Query("select distinct l from ElectiveList l left join fetch l.courses where l.specialization.id = :id order by l.name")
    List<ElectiveList> findBySpecialization(@Param("id") Integer specializationId);

    boolean existsBySpecializationIdAndNameIgnoreCase(Integer specializationId, String name);

    boolean existsByCoursesId(Integer courseId);

    boolean existsBySpecializationId(Integer specializationId);
}
