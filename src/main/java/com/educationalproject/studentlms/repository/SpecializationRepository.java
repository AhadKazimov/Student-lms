package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Specialization;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpecializationRepository extends JpaRepository<Specialization, Integer> {

    java.util.Optional<Specialization> findByCodeIgnoreCase(String code);

    boolean existsByDepartmentId(Integer departmentId);
}
