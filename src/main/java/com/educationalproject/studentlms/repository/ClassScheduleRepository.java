package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.ClassSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassScheduleRepository extends JpaRepository<ClassSchedule, Integer> {
}