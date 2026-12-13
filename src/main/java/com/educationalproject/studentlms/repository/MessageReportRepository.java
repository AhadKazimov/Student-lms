package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.MessageReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MessageReportRepository extends JpaRepository<MessageReport, Integer> {

    boolean existsByMessageIdAndReportedById(Integer messageId, Integer userId);

    /** Open reports (oldest first), one row per report, with the message and both people loaded. */
    @Query(value = """
            select r from MessageReport r join fetch r.message m join fetch m.sender join fetch r.reportedBy
            where r.outcome is null order by r.createdAt asc
            """, countQuery = "select count(r) from MessageReport r where r.outcome is null")
    Page<MessageReport> findOpen(Pageable pageable);

    List<MessageReport> findByMessageIdAndOutcomeIsNull(Integer messageId);

    long countByOutcomeIsNull();
}
