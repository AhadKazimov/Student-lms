package com.educationalproject.studentlms.repository;

import org.springframework.data.domain.Page;
import com.educationalproject.studentlms.entity.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Integer> {
    Optional<User> findByEmail(String email);

    Optional<User> findByExternalId(String externalId);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByUniversityNumber(String universityNumber);

    /** Active users other than excludeUserId whose full name or email contains the query (case-insensitive). */
    @Query("""
            select u from User u
            where u.isActive = true and u.id <> :excludeUserId
              and (locate(lower(:query), lower(concat(u.firstName, ' ', u.lastName))) > 0
                   or locate(lower(:query), lower(u.email)) > 0)
            order by u.firstName, u.lastName
            """)
    List<User> searchActiveUsers(@Param("query") String query,
                                 @Param("excludeUserId") Integer excludeUserId,
                                 Pageable pageable);

    /** Optionally one role; the query matches name, email or university number (case-insensitive). */
    @Query(value = """
            select u from User u
            where (:role is null or u.role = :role)
              and (:query is null
                   or locate(lower(:query), lower(concat(u.firstName, ' ', u.lastName))) > 0
                   or locate(lower(:query), lower(u.email)) > 0
                   or locate(lower(:query), lower(u.universityNumber)) > 0)
            order by u.lastName, u.firstName, u.id
            """, countQuery = """
            select count(u) from User u
            where (:role is null or u.role = :role)
              and (:query is null
                   or locate(lower(:query), lower(concat(u.firstName, ' ', u.lastName))) > 0
                   or locate(lower(:query), lower(u.email)) > 0
                   or locate(lower(:query), lower(u.universityNumber)) > 0)
            """)
    Page<User> searchForAdmin(@Param("role") User.Role role, @Param("query") String query, Pageable pageable);

    /** Accounts of one role that can log in (a missing active flag counts as active). */
    @Query("select count(u) from User u where u.role = :role and (u.isActive is null or u.isActive = true)")
    long countActiveByRole(@Param("role") User.Role role);

    /** Students who are studying: not on leave, graduated or withdrawn, and not deactivated. */
    @Query("""
            select count(s) from Student s join s.user u where u.role = com.educationalproject.studentlms.entity.User.Role.STUDENT
              and (u.isActive is null or u.isActive = true) and (s.status is null or s.status = 'ACTIVE')
            """)
    long countActiveStudents();
}
