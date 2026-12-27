package com.educationalproject.studentlms.mail;

import com.educationalproject.studentlms.entity.EmailOutbox;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.EmailOptOutRepository;
import com.educationalproject.studentlms.repository.EmailOutboxRepository;
import com.educationalproject.studentlms.util.ServerMessages;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Puts emails in the outbox. Always inside the transaction of the change they are about (Propagation.MANDATORY),
 * like the audit log: a refused change queues nothing, and a saved change cannot lose its email. Sending is
 * left to OutboxSender, so a slow or broken mail server never holds up the change.
 * Emails say that something happened and link to it; they never contain a grade or a message's text.
 */
@Service
public class Notifications {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);

    private final EmailOutboxRepository outbox;
    private final EmailOptOutRepository optOuts;
    private final MailSettings settings;
    private final Clock clock;
    private final EntityManager em;

    public Notifications(EmailOutboxRepository outbox, EmailOptOutRepository optOuts, MailSettings settings, Clock clock,
                         EntityManager em) {
        this.outbox = outbox;
        this.optOuts = optOuts;
        this.settings = settings;
        this.clock = clock;
        this.em = em;
    }

    /** To every student actively enrolled in the section. Returns how many were queued. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int sendToStudentsOf(Integer sectionId, EmailKind kind, String subject, String text, String path) {
        if (!settings.enabled()) {
            return 0;
        }
        List<User> students = em.createQuery(
                        "select e.student.user from Enrollment e where e.courseSection.id = :s and e.status = 'ACTIVE'", User.class)
                .setParameter("s", sectionId).getResultList();
        return (int) students.stream().filter(u -> send(u, kind, subject, text, path)).count();
    }

    /** To every teacher of the section. Returns how many were queued. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int sendToTeachersOf(Integer sectionId, EmailKind kind, String subject, String text, String path) {
        if (!settings.enabled()) {
            return 0;
        }
        List<User> teachers = em.createQuery(
                        "select t.teacher.user from TeacherCourseSection t where t.courseSection.id = :s", User.class)
                .setParameter("s", sectionId).getResultList();
        return (int) teachers.stream().filter(u -> send(u, kind, subject, text, path)).count();
    }

    /** Whether email is on at all; callers skip building an email's text when it is not. */
    public boolean on() {
        return settings.enabled();
    }

    public static String when(LocalDateTime t) {
        return t == null ? "" : t.format(WHEN);
    }

    /** Queues an email unless email is off, the user cannot get this kind, or has turned it off. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean send(User to, EmailKind kind, String subject, String text, String path) {
        return queue(to, kind, subject, text, path, null, null);
    }

    /**
     * As send, but not again within `window` for the same user and thread (null window: never again).
     * E.g. one email per conversation per hour, or one reminder per assessment.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean sendOncePer(User to, EmailKind kind, String subject, String text, String path,
                               String threadKey, Duration window) {
        return queue(to, kind, subject, text, path, threadKey, window == null ? Duration.ofDays(36_500) : window);
    }

    /** A one-time login code, sent because an admin chose to. Cannot be turned off. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean sendCode(User to, String code, LocalDateTime expiresAt) {
        return queue(to, EmailKind.ACCOUNT_CODE, "Your login code for Student LMS",
                "Your one-time login code is:\n\n    " + code + "\n\n"
                        + "It works once, until " + when(expiresAt) + ". Log in with your email address and this code as"
                        + " the password; you will then choose your own password.",
                "/login", null, null);
    }

    /**
     * The services write emails in English; each is queued in the recipient's own language (see ServerMessages),
     * so one change can email every student in theirs.
     */
    private boolean queue(User to, EmailKind kind, String englishSubject, String englishText, String path, String threadKey,
                          Duration window) {
        if (!settings.enabled() || to == null || to.getEmail() == null || !Boolean.TRUE.equals(to.getIsActive())
                || !kind.isFor(to.getRole())) {
            return false;
        }
        if (kind.canTurnOff() && optOuts.existsByUserIdAndKind(to.getId(), kind.name())) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now(clock).withNano(0);
        if (threadKey != null && outbox.existsInThreadSince(to.getId(), threadKey, now.minus(window))) {
            return false;
        }
        String lang = to.getLanguage();
        String subject = ServerMessages.translate(englishSubject, lang);
        String text = ServerMessages.translate(englishText, lang);
        EmailOutbox e = new EmailOutbox();
        e.setUserId(to.getId());
        e.setToAddress(to.getEmail());
        e.setKind(kind.name());
        e.setSubject(subject.length() > 200 ? subject.substring(0, 197) + "..." : subject);
        e.setBody(body(to, kind, text, path, lang));
        e.setThreadKey(threadKey);
        e.setCreatedAt(now);
        e.setSendAfter(now);
        outbox.save(e);
        return true;
    }

    private String body(User to, EmailKind kind, String text, String path, String lang) {
        String why = ServerMessages.translate(kind.canTurnOff()
                ? "You get this email because of your notification settings. To turn it off: " + settings.link("/account")
                : kind == EmailKind.ACCOUNT_CODE
                ? "You get this email because an administrator issued a login code for your account."
                : kind == EmailKind.WAITLIST_LOST ? "You get this email because you were on a waitlist."
                : "You get this email because it changes which courses you are enrolled in.", lang);
        String hello = ServerMessages.translate("Hello " + to.getFirstName() + ",", lang);
        return hello + "\n\n" + text + "\n\n" + settings.link(path) + "\n\n-- \nStudent LMS. " + why + "\n";
    }
}
