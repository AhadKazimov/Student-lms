package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.EmailOptOut;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmailOptOutRepository extends JpaRepository<EmailOptOut, EmailOptOut.Key> {

    boolean existsByUserIdAndKind(Integer userId, String kind);

    List<EmailOptOut> findByUserId(Integer userId);
}
