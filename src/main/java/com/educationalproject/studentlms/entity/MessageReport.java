package com.educationalproject.studentlms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** A participant reporting a message to the admins. outcome: null while open, then REMOVED or DISMISSED. */
@Entity
@Table(name = "message_reports")
@Getter
@Setter
@NoArgsConstructor
public class MessageReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false)
    private Message message;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reported_by", nullable = false)
    private User reportedBy;

    @Column(name = "reason", length = 300)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by")
    private User resolvedBy;

    @Column(name = "outcome", length = 20)
    private String outcome;

    /** What the message said when it was reported, whatever its sender does to it since. Emptied when resolved. */
    @Column(name = "reported_text", columnDefinition = "TEXT")
    private String reportedText;

    @Column(name = "reported_link", length = 500)
    private String reportedLink;
}
