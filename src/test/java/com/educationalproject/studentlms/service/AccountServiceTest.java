package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.ChangePasswordRequest;
import com.educationalproject.studentlms.dto.ResetPasswordRequest;
import com.educationalproject.studentlms.dto.UserAccountResponse;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    final AuditService audit = org.mockito.Mockito.mock(AuditService.class);

    static final String ADMIN_EMAIL = "admin@university.edu";
    static final String OLD = "old-password-1";

    @Mock UserRepository userRepository;
    final PasswordEncoder encoder = new BCryptPasswordEncoder(4); // low cost: fast tests, same behaviour
    AccountService service;
    User user;

    @BeforeEach
    void setUp() {
        service = new AccountService(userRepository, encoder, audit);
        user = new User();
        user.setId(3);
        user.setFirstName("Ali");
        user.setLastName("Valiyev");
        user.setEmail("ali@university.edu");
        user.setRole(User.Role.STUDENT);
        user.setIsActive(true);
        user.setPasswordHash(encoder.encode(OLD));
        lenient().when(userRepository.findByEmail("ali@university.edu")).thenReturn(Optional.of(user));
        lenient().when(userRepository.findById(3)).thenReturn(Optional.of(user));
        lenient().when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Nested
    class ChangeOwnPassword {

        @Test
        void storesNewPasswordHashed() {
            service.changeOwnPassword("ali@university.edu", change(OLD, "brand-new-pass"));

            assertThat(user.getPasswordHash()).doesNotContain("brand-new-pass");
            assertThat(encoder.matches("brand-new-pass", user.getPasswordHash())).isTrue();
            assertThat(encoder.matches(OLD, user.getPasswordHash())).isFalse();
        }

        @Test
        void wrongCurrentPasswordIsRejected() {
            assertThatThrownBy(() -> service.changeOwnPassword("ali@university.edu", change("guess-123", "brand-new-pass")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Current password is incorrect");
            verify(userRepository, never()).save(any());
        }

        @Test
        void missingCurrentPasswordIsRejected() {
            assertThatThrownBy(() -> service.changeOwnPassword("ali@university.edu", change(null, "brand-new-pass")))
                    .hasMessage("currentPassword is required");
        }

        @Test
        void shortNewPasswordIsRejected() {
            assertThatThrownBy(() -> service.changeOwnPassword("ali@university.edu", change(OLD, "short")))
                    .hasMessage("newPassword must be at least 8 characters");
            verify(userRepository, never()).save(any());
        }

        @Test
        void sameAsCurrentIsRejected() {
            assertThatThrownBy(() -> service.changeOwnPassword("ali@university.edu", change(OLD, OLD)))
                    .hasMessage("newPassword must be different from the current password");
        }
    }

    @Nested
    class AdminActions {

        @Test
        void deactivatesAndReactivates() {
            UserAccountResponse off = service.setActive(ADMIN_EMAIL, 3, false);
            assertThat(off.isActive()).isFalse();
            assertThat(user.getIsActive()).isFalse();

            UserAccountResponse on = service.setActive(ADMIN_EMAIL, 3, true);
            assertThat(on.isActive()).isTrue();
        }

        @Test
        void adminCannotDeactivateThemself() {
            user.setEmail(ADMIN_EMAIL);

            assertThatThrownBy(() -> service.setActive("ADMIN@university.edu", 3, false))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("You cannot deactivate your own account");
            assertThat(user.getIsActive()).isTrue();
        }

        @Test
        void unknownUserIsBadRequest() {
            assertThatThrownBy(() -> service.setActive(ADMIN_EMAIL, 99, false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("User not found: 99");
        }

        @Test
        void resetSetsNewPasswordWithoutTheOldOne() {
            ResetPasswordRequest r = new ResetPasswordRequest();
            r.setNewPassword("temporary-pass");

            service.resetPassword(3, r);

            assertThat(encoder.matches("temporary-pass", user.getPasswordHash())).isTrue();
        }

        @Test
        void resetChecksLength() {
            ResetPasswordRequest r = new ResetPasswordRequest();
            r.setNewPassword("x".repeat(73));

            assertThatThrownBy(() -> service.resetPassword(3, r)).hasMessage("newPassword must be at most 72 characters");
        }

        @Test
        void responseHasNoPasswordHash() {
            UserAccountResponse r = service.getAccount(3);

            assertThat(r.getEmail()).isEqualTo("ali@university.edu");
            assertThat(r.getRole()).isEqualTo("STUDENT");
            assertThat(UserAccountResponse.class.getDeclaredFields())
                    .extracting(java.lang.reflect.Field::getName).doesNotContain("passwordHash");
        }
    }

    private static ChangePasswordRequest change(String current, String next) {
        ChangePasswordRequest r = new ChangePasswordRequest();
        r.setCurrentPassword(current);
        r.setNewPassword(next);
        return r;
    }
}
