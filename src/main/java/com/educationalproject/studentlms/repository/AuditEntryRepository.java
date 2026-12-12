package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.AuditEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface AuditEntryRepository extends JpaRepository<AuditEntry, Long> {

    /** Newest first. userId matches who made the change or whom it was about. Every filter is optional. */
    @Query("""
            select a from AuditEntry a
            where (:sectionId is null or a.courseSectionId = :sectionId)
              and (:userId is null or a.actorUserId = :userId or a.subjectUserId = :userId)
              and (:action is null or a.action = :action)
              and (:from is null or a.createdAt >= :from)
              and (:to is null or a.createdAt < :to)
            order by a.createdAt desc, a.id desc
            """)
    Page<AuditEntry> search(@Param("sectionId") Integer sectionId, @Param("userId") Integer userId,
                            @Param("action") String action, @Param("from") LocalDateTime from,
                            @Param("to") LocalDateTime to, Pageable pageable);
}
