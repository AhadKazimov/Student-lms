package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.AcademicYear;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademicYearRepository extends JpaRepository<AcademicYear, Integer> {

    java.util.Optional<AcademicYear> findByNameIgnoreCase(String name);
}
