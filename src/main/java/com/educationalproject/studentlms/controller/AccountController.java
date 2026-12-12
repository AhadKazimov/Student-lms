package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.ChangePasswordRequest;
import com.educationalproject.studentlms.dto.MeResponse;
import com.educationalproject.studentlms.service.AccountService;
import com.educationalproject.studentlms.service.CurrentUserService;
import org.springframework.web.bind.annotation.GetMapping;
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
    private final CurrentUserService currentUserService;

    public AccountController(AccountService accountService, CurrentUserService currentUserService) {
        this.accountService = accountService;
        this.currentUserService = currentUserService;
    }

    /** The logged-in user: name, email, role, and their student or teacher id. */
    @GetMapping("/me")
    public MeResponse me(Authentication authentication) {
        return currentUserService.me(authentication.getName());
    }

    @PostMapping("/password")
    public ResponseEntity<Map<String, String>> changePassword(@RequestBody ChangePasswordRequest request,
                                                              Authentication authentication) {
        // Other sessions end; the new token keeps this one going.
        String token = accountService.changeOwnPassword(authentication.getName(), request);
        return ResponseEntity.ok(Map.of("message", "Password changed", "token", token));
    }
}
