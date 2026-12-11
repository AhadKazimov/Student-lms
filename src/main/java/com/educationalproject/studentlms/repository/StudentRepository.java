package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Integer> {
    Optional<Student> findByUserId(Integer userId);

    @org.springframework.data.jpa.repository.Query("select s.user.id, s.id from Student s where s.user.id in :userIds")
    java.util.List<Object[]> findIdsByUserIds(@org.springframework.data.repository.query.Param("userIds") java.util.Collection<Integer> userIds);
}
