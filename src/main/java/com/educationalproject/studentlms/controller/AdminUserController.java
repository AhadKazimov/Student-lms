package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.ChangeRoleRequest;
import com.educationalproject.studentlms.service.RoleChangeService;

import com.educationalproject.studentlms.dto.OneTimeCodeResponse;
import com.educationalproject.studentlms.dto.UserAccountResponse;
import com.educationalproject.studentlms.service.AccountService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Control over login accounts: activate, deactivate, change role, issue a one-time login code. Admins do all of it;
 * a registrar does it for students and teachers, and cannot change roles.
 */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AccountService accountService;
    private final RoleChangeService roleChangeService;

    public AdminUserController(AccountService accountService, RoleChangeService roleChangeService) {
        this.accountService = accountService;
        this.roleChangeService = roleChangeService;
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

    /**
     * Moves the account to another role (STUDENT, TEACHER or ADMIN). Their old records are kept, and their
     * sessions end so the new menu applies at their next login. See RoleChangeService for the rules.
     */
    @PostMapping("/{id}/role")
    public ResponseEntity<UserAccountResponse> changeRole(@PathVariable Integer id,
                                                          @RequestBody ChangeRoleRequest request,
                                                          Authentication authentication) {
        return ResponseEntity.ok(roleChangeService.changeRole(authentication.getName(), id, request));
    }

    /**
     * A one-time login code for someone who forgot their password, shown once. Their old password stops
     * working and their sessions end; after logging in with the code they must choose a new password.
     */
    @PostMapping("/{id}/reset-code")
    public ResponseEntity<OneTimeCodeResponse> resetCode(@PathVariable Integer id,
                                                         @RequestParam(defaultValue = "false") boolean email,
                                                         Authentication authentication) {
        return ResponseEntity.ok(accountService.issueCode(authentication.getName(), id, email));
    }
}
