package com.educationalproject.studentlms.mail;

import com.educationalproject.studentlms.entity.EmailOutbox;
import com.educationalproject.studentlms.repository.EmailOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Sends what is waiting in the outbox, every minute. Each email is sent and marked in its own transaction. A
 * failure is tried again after 1, 5 and 30 minutes, then every hour, and given up a day after the email was
 * queued. Login-code emails lose their text once sent or given up, so the code is not kept readable.
 */
@Component
public class OutboxSender {

    private static final Logger log = LoggerFactory.getLogger(OutboxSender.class);
    static final List<Duration> RETRY_AFTER = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(30), Duration.ofHours(1));
    static final Duration GIVE_UP_AFTER = Duration.ofDays(1);
    private static final int BATCH = 50;

    private final EmailOutboxRepository outbox;
    private final MailGateway gateway;
    private final MailSettings settings;
    private final Clock clock;
    private final TransactionTemplate tx;

    public OutboxSender(EmailOutboxRepository outbox, MailGateway gateway, MailSettings settings, Clock clock,
                        PlatformTransactionManager transactions) {
        this.outbox = outbox;
        this.gateway = gateway;
        this.settings = settings;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactions);
    }

    /** Sends the emails that are due; returns how many went out. */
    @Scheduled(fixedDelayString = "${app.mail.poll-ms:60000}", initialDelayString = "${app.mail.initial-delay-ms:30000}")
    public int sendDue() {
        if (!settings.enabled()) {
            return 0;
        }
        List<Integer> due = tx.execute(s -> outbox.findDueIds(now(), PageRequest.of(0, BATCH)));
        int sent = 0;
        for (Integer id : due) {
            Boolean ok = tx.execute(s -> sendOne(id));
            if (Boolean.TRUE.equals(ok)) {
                sent++;
            }
        }
        return sent;
    }

    private boolean sendOne(Integer id) {
        EmailOutbox e = outbox.findById(id).orElse(null);
        if (e == null || e.getSentAt() != null || e.getFailedAt() != null) {
            return false;
        }
        LocalDateTime now = now();
        try {
            gateway.send(e.getToAddress(), e.getSubject(), e.getBody());
            e.setSentAt(now);
            e.setLastError(null);
            forgetCode(e);
            return true;
        } catch (RuntimeException ex) {
            e.setAttempts(e.getAttempts() + 1);
            String why = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            e.setLastError(why.length() > 500 ? why.substring(0, 500) : why);
            if (!now.isBefore(e.getCreatedAt().plus(GIVE_UP_AFTER))) {
                e.setFailedAt(now);
                forgetCode(e);
                log.warn("Gave up sending email {} ({}) to user {}: {}", e.getId(), e.getKind(), e.getUserId(), why);
            } else {
                e.setSendAfter(now.plus(RETRY_AFTER.get(Math.min(e.getAttempts(), RETRY_AFTER.size()) - 1)));
            }
            return false;
        }
    }

    private static void forgetCode(EmailOutbox e) {
        if (EmailKind.ACCOUNT_CODE.name().equals(e.getKind())) {
            e.setBody(null);
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).withNano(0);
    }
}
