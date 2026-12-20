package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.mail.EmailSettingsService;
import com.educationalproject.studentlms.mail.EmailSettingsService.EmailSettings;
import com.educationalproject.studentlms.mail.EmailSettingsService.UpdateEmailSettings;
import org.springframework.web.bind.annotation.PutMapping;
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
    private final EmailSettingsService emailSettings;

    public AccountController(AccountService accountService, CurrentUserService currentUserService,
                             EmailSettingsService emailSettings) {
        this.accountService = accountService;
        this.currentUserService = currentUserService;
        this.emailSettings = emailSettings;
    }

    /** Which emails this user gets; account emails cannot be turned off. */
    @GetMapping("/email-settings")
    public EmailSettings emailSettings(Authentication authentication) {
        return emailSettings.get(authentication.getName());
    }

    /** Turns off the kinds listed in "off" and turns every other kind back on. */
    @PutMapping("/email-settings")
    public EmailSettings updateEmailSettings(@RequestBody UpdateEmailSettings request, Authentication authentication) {
        return emailSettings.update(authentication.getName(), request);
    }

    /** The language the user picked (en, az or ru); their emails are written in it. */
    @PutMapping("/language")
    public Map<String, String> setLanguage(@RequestBody Map<String, String> request, Authentication authentication) {
        return Map.of("language", accountService.setLanguage(authentication.getName(), request.get("language")));
    }

    /** The logged-in user: name, email, role, and their student or teacher id. */
    @GetMapping("/me")
    public MeResponse me(Authentication authentication) {
        return currentUserService.me(authentication.getName());
    }

    /** "Stay logged in": a new token for this session, valid for the full time again. */
    @PostMapping("/session")
    public Map<String, String> renewSession(Authentication authentication) {
        return Map.of("token", accountService.renewSession(authentication.getName()));
    }

    @PostMapping("/password")
    public ResponseEntity<Map<String, String>> changePassword(@RequestBody ChangePasswordRequest request,
                                                              Authentication authentication) {
        // Other sessions end; the new token keeps this one going.
        String token = accountService.changeOwnPassword(authentication.getName(), request);
        return ResponseEntity.ok(Map.of("message", "Password changed", "token", token));
    }
}
