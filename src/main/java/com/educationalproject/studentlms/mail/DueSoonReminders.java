package com.educationalproject.studentlms.mail;

import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.User;
import jakarta.persistence.EntityManager;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Every hour: reminds students of an assessment due within 24 hours that they have not handed in. Each student
 * gets one reminder per assessment.
 */
@Component
public class DueSoonReminders {

    static final Duration AHEAD = Duration.ofHours(24);

    private final EntityManager em;
    private final Notifications notifications;
    private final MailSettings settings;
    private final Clock clock;
    private final TransactionTemplate tx;

    public DueSoonReminders(EntityManager em, Notifications notifications, MailSettings settings, Clock clock,
                            PlatformTransactionManager transactions) {
        this.em = em;
        this.notifications = notifications;
        this.settings = settings;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactions);
    }

    /** Queues the reminders that are due; returns how many. */
    @Scheduled(fixedDelayString = "${app.mail.due-soon-ms:3600000}", initialDelayString = "${app.mail.initial-delay-ms:30000}")
    public int remind() {
        if (!settings.enabled()) {
            return 0;
        }
        Integer queued = tx.execute(s -> {
            LocalDateTime now = LocalDateTime.now(clock);
            List<Object[]> due = em.createQuery("""
                    select a, e.student.user from Assessment a, Enrollment e
                    where e.courseSection = a.courseSection and e.status = 'ACTIVE'
                      and a.dueDate > :now and a.dueDate <= :until
                      and a.courseSection.gradesSubmittedAt is null
                      and not exists (select 1 from Submission sub where sub.assessment = a and sub.student = e.student)""",
                    Object[].class)
                    .setParameter("now", now).setParameter("until", now.plus(AHEAD))
                    .getResultList();
            int n = 0;
            for (Object[] row : due) {
                Assessment a = (Assessment) row[0];
                User student = (User) row[1];
                String course = a.getCourseSection().getCourse().getCourseCode();
                if (notifications.sendOncePer(student, EmailKind.DUE_SOON, "Due soon: " + a.getTitle() + " (" + course + ")",
                        a.getTitle() + " in " + course + " is due on " + Notifications.when(a.getDueDate())
                                + ", and you have not handed it in yet.",
                        "/courses/" + a.getCourseSection().getId(), "due:" + a.getId(), null)) {
                    n++;
                }
            }
            return n;
        });
        return queued == null ? 0 : queued;
    }
}
