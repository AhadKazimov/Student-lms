package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Teacher;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TeacherRepository extends JpaRepository<Teacher, Integer> {
    Optional<Teacher> findByUserId(Integer userId);

    @org.springframework.data.jpa.repository.Query("select t.user.id, t.id from Teacher t where t.user.id in :userIds")
    java.util.List<Object[]> findIdsByUserIds(@org.springframework.data.repository.query.Param("userIds") java.util.Collection<Integer> userIds);

    boolean existsByDepartmentId(Integer departmentId);

    boolean existsBySpecializationId(Integer specializationId);
}
