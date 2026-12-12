package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.EmailOutbox;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface EmailOutboxRepository extends JpaRepository<EmailOutbox, Integer> {

    /** Emails due to be sent now, oldest first. */
    @Query("""
            select e.id from EmailOutbox e
            where e.sentAt is null and e.failedAt is null and e.sendAfter <= :now
            order by e.sendAfter, e.id""")
    List<Integer> findDueIds(@Param("now") LocalDateTime now, Pageable limit);

    /** Whether this user already got (or will get) an email of this thread since the given time. */
    @Query("""
            select count(e) > 0 from EmailOutbox e
            where e.userId = :userId and e.threadKey = :threadKey and e.createdAt >= :since""")
    boolean existsInThreadSince(@Param("userId") Integer userId, @Param("threadKey") String threadKey,
                                @Param("since") LocalDateTime since);

    /** status: WAITING (not sent yet, still trying), FAILED (given up) or SENT; null for all. Newest first. */
    @Query(value = """
            select e from EmailOutbox e
            where (:status is null
                   or (:status = 'WAITING' and e.sentAt is null and e.failedAt is null)
                   or (:status = 'FAILED' and e.failedAt is not null)
                   or (:status = 'SENT' and e.sentAt is not null))
            order by e.createdAt desc, e.id desc""",
            countQuery = """
            select count(e) from EmailOutbox e
            where (:status is null
                   or (:status = 'WAITING' and e.sentAt is null and e.failedAt is null)
                   or (:status = 'FAILED' and e.failedAt is not null)
                   or (:status = 'SENT' and e.sentAt is not null))""")
    Page<EmailOutbox> findForAdmin(@Param("status") String status, Pageable pageable);

    @Query("select count(e) from EmailOutbox e where e.sentAt is null and e.failedAt is null")
    long countWaiting();

    @Query("select count(e) from EmailOutbox e where e.failedAt is not null")
    long countFailed();

    @Query("select count(e) from EmailOutbox e where e.sentAt >= :since")
    long countSentSince(@Param("since") LocalDateTime since);
}
