package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.MessageTextRequest;
import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.service.MessageModerationService;
import com.educationalproject.studentlms.service.MessageModerationService.ReportView;
import com.educationalproject.studentlms.service.MessageModerationService.WordView;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Reported messages and the blocked-word list (admins only, as all of /api/admin). */
@RestController
@RequestMapping("/api/admin/messages")
public class AdminMessageController {

    private final MessageModerationService moderation;

    public AdminMessageController(MessageModerationService moderation) {
        this.moderation = moderation;
    }

    /** Open reports, oldest first. */
    @GetMapping("/reports")
    public PageView<ReportView> reports(@RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return moderation.openReports(page, size);
    }

    @GetMapping("/reports/count")
    public Map<String, Long> openCount() {
        return Map.of("open", moderation.openReportCount());
    }

    /** Removes a message's content for good; text is the reason (required), kept in the audit log. */
    @PostMapping("/{messageId}/remove")
    public Map<String, String> remove(@PathVariable Integer messageId, @RequestBody MessageTextRequest request, Authentication auth) {
        moderation.remove(auth.getName(), messageId, request.text());
        return Map.of("message", "Message removed");
    }

    /** Closes a message's open reports and leaves the message as it is. */
    @PostMapping("/{messageId}/dismiss")
    public Map<String, String> dismiss(@PathVariable Integer messageId, Authentication auth) {
        moderation.dismiss(auth.getName(), messageId);
        return Map.of("message", "Reports dismissed");
    }

    @GetMapping("/blocked-words")
    public List<WordView> words() {
        return moderation.blockedWords();
    }

    /** text: a word or phrase; a trailing * also blocks words starting with it. */
    @PostMapping("/blocked-words")
    public WordView addWord(@RequestBody MessageTextRequest request) {
        return moderation.addBlockedWord(request.text());
    }

    @DeleteMapping("/blocked-words/{id}")
    public Map<String, String> removeWord(@PathVariable Integer id) {
        moderation.removeBlockedWord(id);
        return Map.of("message", "Removed from the list");
    }
}
