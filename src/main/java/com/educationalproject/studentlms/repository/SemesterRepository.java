package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Semester;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SemesterRepository extends JpaRepository<Semester, Integer> {
}