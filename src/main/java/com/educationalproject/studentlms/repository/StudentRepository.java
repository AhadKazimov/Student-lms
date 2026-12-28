package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Integer> {
    Optional<Student> findByUserId(Integer userId);

    /**
     * Locks the student's row, so two enrollments of one student in different sections cannot each miss the other when
     * they check the credit limit and clashes. Take it after the section's lock, in a READ COMMITTED transaction.
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from Student s where s.id = :id")
    Optional<Student> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") Integer id);

    @org.springframework.data.jpa.repository.Query("select s.user.id, s.id from Student s where s.user.id in :userIds")
    java.util.List<Object[]> findIdsByUserIds(@org.springframework.data.repository.query.Param("userIds") java.util.Collection<Integer> userIds);

    /** The status as it is in the database now, whatever an entity loaded before the lock says. */
    @org.springframework.data.jpa.repository.Query("select s.status from Student s where s.id = :id")
    String findStatus(@org.springframework.data.repository.query.Param("id") Integer id);

    boolean existsBySpecializationId(Integer specializationId);
}
