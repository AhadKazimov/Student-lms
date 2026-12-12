package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.mail.EmailSettingsService;
import com.educationalproject.studentlms.mail.EmailSettingsService.OutboxCounts;
import com.educationalproject.studentlms.mail.EmailSettingsService.OutboxRow;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The email outbox, read only: what is waiting, what was sent and what failed. Never the emails' text. */
@RestController
@RequestMapping("/api/admin/email")
public class AdminEmailController {

    private final EmailSettingsService email;

    public AdminEmailController(EmailSettingsService email) {
        this.email = email;
    }

    /** Newest first; status WAITING, FAILED or SENT, or all. */
    @GetMapping("/outbox")
    public PageView<OutboxRow> outbox(@RequestParam(required = false) String status,
                                      @RequestParam(required = false) Integer page,
                                      @RequestParam(required = false) Integer size) {
        return email.outbox(status, page, size);
    }

    /** Whether email is on, and how many emails are waiting, have failed, or were sent in the last day. */
    @GetMapping("/counts")
    public OutboxCounts counts() {
        return email.counts();
    }
}
