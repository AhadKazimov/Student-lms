package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Department;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DepartmentRepository extends JpaRepository<Department, Integer> {

    java.util.Optional<Department> findByCodeIgnoreCase(String code);
}
