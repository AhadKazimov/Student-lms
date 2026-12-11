package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Semester;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SemesterRepository extends JpaRepository<Semester, Integer> {

    java.util.List<Semester> findByAcademicYearId(Integer academicYearId);

    /** Transcript rows that point at this semester (there is no entity for that table). */
    @org.springframework.data.jpa.repository.Query(value = "select count(*) from transcript_courses where semester_id = :id",
            nativeQuery = true)
    long countTranscriptRows(@org.springframework.data.repository.query.Param("id") Integer id);
}
