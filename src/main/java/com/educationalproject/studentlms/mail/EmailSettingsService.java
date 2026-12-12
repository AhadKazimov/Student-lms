package com.educationalproject.studentlms.mail;

import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.entity.EmailOptOut;
import com.educationalproject.studentlms.entity.EmailOutbox;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.EmailOptOutRepository;
import com.educationalproject.studentlms.repository.EmailOutboxRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.util.Paging;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Which emails a user gets (Account page), and the outbox as the admin sees it. */
@Service
public class EmailSettingsService {

    public record KindSetting(String kind, String label, boolean on, boolean canTurnOff) {
    }

    /** emailEnabled false: the LMS sends no email at all yet (no mail server set up). */
    public record EmailSettings(boolean emailEnabled, List<KindSetting> kinds) {
    }

    public record UpdateEmailSettings(List<String> off) {
    }

    /** One email as the admin sees it: never its text, which can hold a login code. */
    public record OutboxRow(Integer id, LocalDateTime createdAt, String toAddress, String kind, String subject,
                            String status, int attempts, String lastError, LocalDateTime sendAfter,
                            LocalDateTime sentAt, LocalDateTime failedAt) {
    }

    public record OutboxCounts(boolean emailEnabled, long waiting, long failed, long sentLastDay) {
    }

    private final UserRepository users;
    private final EmailOptOutRepository optOuts;
    private final EmailOutboxRepository outbox;
    private final MailSettings settings;
    private final Clock clock;

    public EmailSettingsService(UserRepository users, EmailOptOutRepository optOuts, EmailOutboxRepository outbox,
                                MailSettings settings, Clock clock) {
        this.users = users;
        this.optOuts = optOuts;
        this.outbox = outbox;
        this.settings = settings;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public EmailSettings get(String email) {
        User user = user(email);
        Set<String> off = new HashSet<>();
        optOuts.findByUserId(user.getId()).forEach(o -> off.add(o.getKind()));
        List<KindSetting> kinds = Arrays.stream(EmailKind.values())
                .filter(k -> k.isFor(user.getRole()))
                .map(k -> new KindSetting(k.name(), k.label(), !k.canTurnOff() || !off.contains(k.name()), k.canTurnOff()))
                .toList();
        return new EmailSettings(settings.enabled(), kinds);
    }

    /** Replaces the user's choices: every kind listed in off is turned off, every other one on. */
    @Transactional
    public EmailSettings update(String email, UpdateEmailSettings request) {
        User user = user(email);
        if (request == null || request.off() == null) {
            throw new IllegalArgumentException("off is required: the list of email kinds to turn off (may be empty)");
        }
        Set<String> off = new HashSet<>();
        for (String name : request.off()) {
            EmailKind kind = kind(name);
            if (!kind.canTurnOff()) {
                throw new IllegalArgumentException(kind.label() + " cannot be turned off");
            }
            if (!kind.isFor(user.getRole())) {
                throw new IllegalArgumentException("This account does not get " + kind.name() + " emails");
            }
            off.add(kind.name());
        }
        List<EmailOptOut> current = optOuts.findByUserId(user.getId());
        current.stream().filter(o -> !off.contains(o.getKind())).forEach(optOuts::delete);
        Set<String> already = new HashSet<>();
        current.forEach(o -> already.add(o.getKind()));
        off.stream().filter(k -> !already.contains(k)).forEach(k -> optOuts.save(new EmailOptOut(user.getId(), k)));
        optOuts.flush();
        return get(email);
    }

    /** The outbox, newest first; status WAITING, FAILED or SENT, or null for all. */
    @Transactional(readOnly = true)
    public PageView<OutboxRow> outbox(String status, Integer page, Integer size) {
        String s = status == null || status.isBlank() ? null : status.strip().toUpperCase(Locale.ROOT);
        if (s != null && !List.of("WAITING", "FAILED", "SENT").contains(s)) {
            throw new IllegalArgumentException("status must be one of WAITING, FAILED, SENT");
        }
        return PageView.of(outbox.findForAdmin(s, Paging.of(page, size)), rows -> rows.stream().map(this::row).toList());
    }

    @Transactional(readOnly = true)
    public OutboxCounts counts() {
        return new OutboxCounts(settings.enabled(), outbox.countWaiting(), outbox.countFailed(),
                outbox.countSentSince(LocalDateTime.now(clock).minusDays(1)));
    }

    private OutboxRow row(EmailOutbox e) {
        String status = e.getSentAt() != null ? "SENT" : e.getFailedAt() != null ? "FAILED" : "WAITING";
        return new OutboxRow(e.getId(), e.getCreatedAt(), e.getToAddress(), e.getKind(), e.getSubject(), status,
                e.getAttempts(), e.getLastError(), e.getSendAfter(), e.getSentAt(), e.getFailedAt());
    }

    private static EmailKind kind(String name) {
        try {
            return EmailKind.valueOf(name == null ? "" : name.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown email kind: " + name);
        }
    }

    private User user(String email) {
        return users.findByEmail(email).orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
    }
}
