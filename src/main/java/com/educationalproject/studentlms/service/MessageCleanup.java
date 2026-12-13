package com.educationalproject.studentlms.service;

import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Deletes messages older than app.messages.retention-months (6 by default; 0 keeps them for good): two minutes
 * after the app starts, then every 6 hours. Messages with an open report wait until an admin has dealt with it.
 * Conversations left without messages go too. Works in batches, so it never locks the table for long.
 */
@Component
public class MessageCleanup {

    private static final Logger log = LoggerFactory.getLogger(MessageCleanup.class);
    private static final int BATCH = 1000;

    private final EntityManager em;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final int months;

    public MessageCleanup(EntityManager em, PlatformTransactionManager transactions, Clock clock,
                          @Value("${app.messages.retention-months:6}") int months) {
        this.em = em;
        this.tx = new TransactionTemplate(transactions);
        this.clock = clock;
        this.months = months;
    }

    @Scheduled(initialDelayString = "${app.messages.cleanup-initial-delay-ms:120000}",
               fixedDelayString = "${app.messages.cleanup-every-ms:21600000}")
    public void scheduled() {
        run();
    }

    /** Deletes what is due; returns how many messages went. */
    public int run() {
        if (months <= 0) {
            return 0;
        }
        LocalDateTime cutoff = LocalDateTime.now(clock).minusMonths(months);
        int total = 0;
        int n;
        do {
            n = tx.execute(s -> em.createNativeQuery("""
                            DELETE FROM messages WHERE sent_at < :cutoff
                              AND id NOT IN (SELECT message_id FROM (SELECT message_id FROM message_reports
                                                                     WHERE outcome IS NULL) open_reports)
                            LIMIT %d""".formatted(BATCH))
                    .setParameter("cutoff", cutoff).executeUpdate());
            total += n;
        } while (n == BATCH);
        Integer emptied = tx.execute(s -> em.createNativeQuery("""
                        DELETE FROM conversations WHERE created_at < :cutoff
                          AND NOT EXISTS (SELECT 1 FROM messages m WHERE m.conversation_id = conversations.id)""")
                .setParameter("cutoff", cutoff).executeUpdate());
        if (total > 0 || (emptied != null && emptied > 0)) {
            log.info("Deleted {} messages older than {} months and {} empty conversations", total, months, emptied);
        }
        return total;
    }
}
