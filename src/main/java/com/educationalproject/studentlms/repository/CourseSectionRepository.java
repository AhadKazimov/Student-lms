package com.educationalproject.studentlms.repository;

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
}