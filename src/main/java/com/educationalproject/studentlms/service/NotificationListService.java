package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.UserNotificationRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.util.Paging;
import com.educationalproject.studentlms.util.ServerMessages;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/** A user's notifications in the app (the bell). mail.Notifications writes them, with the emails. */
@Service
@Transactional
public class NotificationListService {

    public record NotificationView(Integer id, String kind, String title, String text, String path,
                                   LocalDateTime createdAt, boolean read) {
    }

    private final UserNotificationRepository notifications;
    private final UserRepository users;
    private final Clock clock;
    private final int keepDays;

    public NotificationListService(UserNotificationRepository notifications, UserRepository users, Clock clock,
                                   @Value("${app.notifications.keep-days:180}") int keepDays) {
        this.notifications = notifications;
        this.users = users;
        this.clock = clock;
        this.keepDays = keepDays;
    }

    /** Newest first, in this language. */
    @Transactional(readOnly = true)
    public PageView<NotificationView> list(String email, String lang, Integer page, Integer size) {
        return PageView.of(notifications.findNewest(userId(email), Paging.of(page, size)), rows -> rows.stream()
                .map(n -> new NotificationView(n.getId(), n.getKind(), ServerMessages.translate(n.getTitle(), lang),
                        ServerMessages.translate(n.getText(), lang), n.getPath(), n.getCreatedAt(), n.getReadAt() != null))
                .toList());
    }

    @Transactional(readOnly = true)
    public long unread(String email) {
        return notifications.countByUserIdAndReadAtIsNull(userId(email));
    }

    /** Someone else's id changes nothing. */
    public void markRead(String email, Integer id) {
        notifications.markRead(userId(email), id, now());
    }

    /** Up to the newest one the user has seen: one that arrived since stays unread. */
    public void markAllRead(String email, Integer upTo) {
        notifications.markAllRead(userId(email), InputValidation.requireValue(upTo, "upTo"), now());
    }

    /** Once a day: notifications older than app.notifications.keep-days go; 0 keeps them for good. */
    @Scheduled(initialDelayString = "${app.notifications.cleanup-initial-delay-ms:180000}", fixedDelay = 86_400_000)
    public void deleteOld() {
        if (keepDays > 0) {
            notifications.deleteOlderThan(now().minusDays(keepDays));
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).withNano(0);
    }

    private Integer userId(String email) {
        return users.findByEmail(email).map(User::getId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
    }
}
