package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Classroom;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassroomRepository extends JpaRepository<Classroom, Integer> {
}