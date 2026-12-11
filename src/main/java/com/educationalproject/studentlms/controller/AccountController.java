package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.ChangePasswordRequest;
import com.educationalproject.studentlms.service.AccountService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** The logged-in user's own account. */
@RestController
@RequestMapping("/api/account")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping("/password")
    public ResponseEntity<Map<String, String>> changePassword(@RequestBody ChangePasswordRequest request,
                                                              Authentication authentication) {
        accountService.changeOwnPassword(authentication.getName(), request);
        return ResponseEntity.ok(Map.of("message", "Password changed"));
    }
}
