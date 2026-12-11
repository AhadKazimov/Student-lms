package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.ChangePasswordRequest;
import com.educationalproject.studentlms.dto.ResetPasswordRequest;
import com.educationalproject.studentlms.dto.UserAccountResponse;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.util.InputValidation;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Passwords and account activation. */
@Service
public class AccountService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AccountService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Any logged-in user changes their own password; the current one must be given. */
    @Transactional
    public void changeOwnPassword(String email, ChangePasswordRequest request) {
        User user = userByEmail(email);
        InputValidation.requireValue(request.getCurrentPassword(), "currentPassword");
        String newPassword = InputValidation.requirePassword(request.getNewPassword(), "newPassword");

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("newPassword must be different from the current password");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    /** The admin sets a new password for someone who forgot theirs. */
    @Transactional
    public UserAccountResponse resetPassword(Integer userId, ResetPasswordRequest request) {
        User user = userById(userId);
        String newPassword = InputValidation.requirePassword(request.getNewPassword(), "newPassword");
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        return toResponse(userRepository.save(user));
    }

    /**
     * Turns a login on or off. A deactivated user cannot log in, and their existing tokens stop working.
     * Admins cannot deactivate themselves, so there is always someone left who can undo it.
     */
    @Transactional
    public UserAccountResponse setActive(String adminEmail, Integer userId, boolean active) {
        User user = userById(userId);
        if (!active && user.getEmail().equalsIgnoreCase(adminEmail)) {
            throw new IllegalStateException("You cannot deactivate your own account");
        }
        user.setIsActive(active);
        return toResponse(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public UserAccountResponse getAccount(Integer userId) {
        return toResponse(userById(userId));
    }

    private User userByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
    }

    private User userById(Integer id) {
        InputValidation.requireValue(id, "userId");
        return userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + id));
    }

    static UserAccountResponse toResponse(User u) {
        UserAccountResponse r = new UserAccountResponse();
        r.setId(u.getId());
        r.setFirstName(u.getFirstName());
        r.setLastName(u.getLastName());
        r.setEmail(u.getEmail());
        r.setRole(u.getRole() == null ? null : u.getRole().name());
        r.setActive(Boolean.TRUE.equals(u.getIsActive()));
        return r;
    }
}
