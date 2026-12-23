package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.entity.BlockedWord;
import com.educationalproject.studentlms.entity.Message;
import com.educationalproject.studentlms.entity.MessageReport;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.BlockedWordRepository;
import com.educationalproject.studentlms.repository.MessageReportRepository;
import com.educationalproject.studentlms.repository.MessageRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.util.Paging;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import static com.educationalproject.studentlms.service.AuditService.event;

/**
 * The admin side of messaging: reported messages (remove with a reason, or dismiss) and the list of blocked
 * words. Admins only read a message when someone in its conversation reported it.
 */
@Service
public class MessageModerationService {

    private final MessageReportRepository reports;
    private final MessageRepository messages;
    private final BlockedWordRepository words;
    private final UserRepository users;
    private final MessageFilter filter;
    private final AuditService audit;
    private final Clock clock;

    public MessageModerationService(MessageReportRepository reports, MessageRepository messages, BlockedWordRepository words,
                                    UserRepository users, MessageFilter filter, AuditService audit, Clock clock) {
        this.reports = reports;
        this.messages = messages;
        this.words = words;
        this.users = users;
        this.filter = filter;
        this.audit = audit;
        this.clock = clock;
    }

    /** An open report, with the message as it was when reported. */
    public record ReportView(Integer reportId, Integer messageId, Integer conversationId, String messageText, String fileUrl,
                             String linkedTask, boolean senderDeleted, LocalDateTime sentAt, Integer senderId, String senderName, String senderRole,
                             Integer reportedById, String reportedByName, String reason, LocalDateTime reportedAt) {
    }

    @Transactional(readOnly = true)
    public PageView<ReportView> openReports(Integer page, Integer size) {
        return PageView.of(reports.findOpen(Paging.of(page, size)), list -> list.stream().map(r -> {
            Message m = r.getMessage();
            User s = m.getSender();
            User by = r.getReportedBy();
            return new ReportView(r.getId(), m.getId(), m.getConversation().getId(), r.getReportedText(), r.getReportedLink(),
                    m.getAssessment() == null ? null : m.getAssessment().getTitle(), m.getDeletedAt() != null, m.getSentAt(), s.getId(),
                    s.getFirstName() + " " + s.getLastName(), s.getRole().name(), by.getId(),
                    by.getFirstName() + " " + by.getLastName(), r.getReason(), r.getCreatedAt());
        }).toList());
    }

    @Transactional(readOnly = true)
    public long openReportCount() {
        return reports.countByOutcomeIsNull();
    }

    /**
     * Takes a message's content away for good (it shows as "removed by an administrator") and closes its reports.
     * The audit log records who removed which message, whose it was and why, but not the text itself.
     */
    @Transactional
    public void remove(String adminEmail, Integer messageId, String reason) {
        String why = reason == null ? "" : reason.strip();
        if (why.isEmpty()) {
            throw new IllegalArgumentException("Give a reason for removing the message");
        }
        if (why.length() > 300) {
            throw new IllegalArgumentException("The reason can be at most 300 characters");
        }
        User admin = admin(adminEmail);
        Message m = messages.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("Message not found: " + messageId));
        if (m.getRemovedBy() != null) {
            throw new IllegalStateException("This message has already been removed");
        }
        MessagingService.clear(m);
        m.setDeletedAt(LocalDateTime.now(clock));
        m.setRemovedBy(admin);
        m.setRemovalReason(why);
        int closed = close(messageId, admin, "REMOVED");
        audit.record(event("MESSAGE_REMOVED", "message", m.getId()).subject(m.getSender()).reason(why)
                .with("conversationId", m.getConversation().getId()).with("reportsClosed", closed));
    }

    /** Closes a message's open reports without changing the message. */
    @Transactional
    public void dismiss(String adminEmail, Integer messageId) {
        User admin = admin(adminEmail);
        Message m = messages.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("Message not found: " + messageId));
        int closed = close(messageId, admin, "DISMISSED");
        if (closed == 0) {
            throw new IllegalStateException("This message has no open reports");
        }
        audit.record(event("MESSAGE_REPORT_DISMISSED", "message", m.getId()).subject(m.getSender())
                .with("reportsClosed", closed));
    }

    private int close(Integer messageId, User admin, String outcome) {
        List<MessageReport> open = reports.findByMessageIdAndOutcomeIsNull(messageId);
        LocalDateTime now = LocalDateTime.now(clock);
        for (MessageReport r : open) {
            r.setOutcome(outcome);
            r.setResolvedAt(now);
            r.setResolvedBy(admin);
            r.setReportedText(null);
            r.setReportedLink(null);
        }
        return open.size();
    }

    // ---------- blocked words ----------

    public record WordView(Integer id, String word) {
    }

    @Transactional(readOnly = true)
    public List<WordView> blockedWords() {
        return words.findAllByOrderByWordAsc().stream().map(w -> new WordView(w.getId(), w.getWord())).toList();
    }

    @Transactional
    public WordView addBlockedWord(String word) {
        String w = MessageFilter.normalizeEntry(word);
        String bare = w.endsWith("*") ? w.substring(0, w.length() - 1).strip() : w;
        if (MessageFilter.tokens(bare).isEmpty()) {
            throw new IllegalArgumentException("Enter a word or phrase");
        }
        if (bare.length() < 2) {
            throw new IllegalArgumentException("A blocked word needs at least 2 letters");
        }
        if (w.length() > 100) {
            throw new IllegalArgumentException("A blocked word or phrase can be at most 100 characters");
        }
        if (words.existsByWord(w)) {
            throw new IllegalStateException("\"" + w + "\" is already on the list");
        }
        BlockedWord b = new BlockedWord();
        b.setWord(w);
        b.setCreatedAt(LocalDateTime.now(clock));
        b = words.save(b);
        audit.record(event("BLOCKED_WORD_ADDED", "blocked_word", b.getId()).with("word", w));
        filter.reload();
        return new WordView(b.getId(), b.getWord());
    }

    @Transactional
    public void removeBlockedWord(Integer id) {
        BlockedWord b = words.findById(id).orElseThrow(() -> new IllegalArgumentException("Blocked word not found: " + id));
        words.delete(b);
        audit.record(event("BLOCKED_WORD_REMOVED", "blocked_word", id).with("word", b.getWord()));
        filter.reload();
    }

    private User admin(String email) {
        return users.findByEmail(email).orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
    }
}
