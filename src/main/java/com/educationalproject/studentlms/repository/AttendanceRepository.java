package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Attendance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AttendanceRepository extends JpaRepository<Attendance, Integer> {
    List<Attendance> findByEnrollmentId(Integer enrollmentId);
}