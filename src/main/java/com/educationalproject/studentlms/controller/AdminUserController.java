package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.ResetPasswordRequest;
import com.educationalproject.studentlms.dto.UserAccountResponse;
import com.educationalproject.studentlms.service.AccountService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin control over login accounts: activate, deactivate, reset password. */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AccountService accountService;

    public AdminUserController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserAccountResponse> get(@PathVariable Integer id) {
        return ResponseEntity.ok(accountService.getAccount(id));
    }

    @PostMapping("/{id}/deactivate")
    public ResponseEntity<UserAccountResponse> deactivate(@PathVariable Integer id, Authentication authentication) {
        return ResponseEntity.ok(accountService.setActive(authentication.getName(), id, false));
    }

    @PostMapping("/{id}/activate")
    public ResponseEntity<UserAccountResponse> activate(@PathVariable Integer id, Authentication authentication) {
        return ResponseEntity.ok(accountService.setActive(authentication.getName(), id, true));
    }

    @PostMapping("/{id}/reset-password")
    public ResponseEntity<UserAccountResponse> resetPassword(@PathVariable Integer id,
                                                             @RequestBody ResetPasswordRequest request) {
        return ResponseEntity.ok(accountService.resetPassword(id, request));
    }
}
