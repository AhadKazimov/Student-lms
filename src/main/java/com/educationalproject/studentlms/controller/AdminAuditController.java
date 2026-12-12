package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.AuditViews.AuditPage;
import com.educationalproject.studentlms.service.AuditQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The audit log, read only. */
@RestController
@RequestMapping("/api/admin/audit")
public class AdminAuditController {

    private final AuditQueryService audit;

    public AdminAuditController(AuditQueryService audit) {
        this.audit = audit;
    }

    /** Newest first. userId matches who made the change or whom it was about; from and to are dates, both included. */
    @GetMapping
    public AuditPage search(@RequestParam(required = false) Integer sectionId,
                            @RequestParam(required = false) Integer userId,
                            @RequestParam(required = false) String action,
                            @RequestParam(required = false) String from,
                            @RequestParam(required = false) String to,
                            @RequestParam(required = false) Integer page,
                            @RequestParam(required = false) Integer size) {
        return audit.search(sectionId, userId, action, from, to, page, size);
    }
}
