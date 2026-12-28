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

    /**
     * Active students who passed every fixed course of their study plan and at least as many courses as it has lines,
     * by name. Whether the others fill its choices is for GraduationService to tell.
     */
    @org.springframework.data.jpa.repository.Query("""
            select s from Student s join fetch s.user u join fetch s.specialization p
            where u.role = com.educationalproject.studentlms.entity.User.Role.STUDENT
              and (s.status is null or s.status = 'ACTIVE')
              and exists (select i.id from StudyPlanItem i where i.specialization.id = p.id)
              and not exists (
                    select i.id from StudyPlanItem i where i.specialization.id = p.id and i.course.id is not null
                      and not exists (
                      select e.id from Enrollment e where e.student.id = s.id and e.courseSection.course.id = i.course.id
                      and (e.status is null or e.status <> 'DROPPED') and e.courseSection.gradesSubmittedAt is not null
                      and e.finalGrade is not null and e.letterGrade <> 'F'))
              and (select count(distinct e.courseSection.course.id) from Enrollment e where e.student.id = s.id
                      and (e.status is null or e.status <> 'DROPPED') and e.courseSection.gradesSubmittedAt is not null
                      and e.finalGrade is not null and e.letterGrade <> 'F')
                  >= (select count(i.id) from StudyPlanItem i where i.specialization.id = p.id)
            order by u.lastName, u.firstName, s.id
            """)
    java.util.List<Student> findLikelyGraduates();

    boolean existsBySpecializationId(Integer specializationId);
}
