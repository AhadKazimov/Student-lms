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
              and (lower(concat(u.firstName, ' ', u.lastName)) like lower(concat('%', :query, '%'))
                   or lower(u.email) like lower(concat('%', :query, '%')))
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
                   or lower(concat(u.firstName, ' ', u.lastName)) like lower(concat('%', :query, '%'))
                   or lower(u.email) like lower(concat('%', :query, '%'))
                   or lower(u.universityNumber) like lower(concat('%', :query, '%')))
            order by u.lastName, u.firstName, u.id
            """, countQuery = """
            select count(u) from User u
            where (:role is null or u.role = :role)
              and (:query is null
                   or lower(concat(u.firstName, ' ', u.lastName)) like lower(concat('%', :query, '%'))
                   or lower(u.email) like lower(concat('%', :query, '%'))
                   or lower(u.universityNumber) like lower(concat('%', :query, '%')))
            """)
    Page<User> searchForAdmin(@Param("role") User.Role role, @Param("query") String query, Pageable pageable);

    /** Accounts of one role that can log in (a missing active flag counts as active). */
    @Query("select count(u) from User u where u.role = :role and (u.isActive is null or u.isActive = true)")
    long countActiveByRole(@Param("role") User.Role role);
}
