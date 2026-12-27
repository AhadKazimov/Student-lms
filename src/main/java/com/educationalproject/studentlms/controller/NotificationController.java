package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.service.NotificationListService;
import com.educationalproject.studentlms.service.NotificationListService.NotificationView;
import com.educationalproject.studentlms.util.ServerMessages;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** The logged-in user's own notifications. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    public record ReadUpTo(Integer upTo) {
    }

    private final NotificationListService notifications;

    public NotificationController(NotificationListService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public PageView<NotificationView> list(Authentication auth,
                                           @RequestHeader(value = "Accept-Language", required = false) String language,
                                           @RequestParam(required = false) Integer page,
                                           @RequestParam(required = false) Integer size) {
        return notifications.list(auth.getName(), ServerMessages.language(language), page, size);
    }

    @GetMapping("/unread")
    public Map<String, Long> unread(Authentication auth) {
        return Map.of("count", notifications.unread(auth.getName()));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@PathVariable Integer id, Authentication auth) {
        notifications.markRead(auth.getName(), id);
    }

    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@RequestBody ReadUpTo request, Authentication auth) {
        notifications.markAllRead(auth.getName(), request.upTo());
    }
}
