package com.educationalproject.studentlms.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordRulesTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            "short1             | newPassword must be at least 8 characters",
            "password123        | newPassword is too common; choose one that is harder to guess",
            "ADMIN1234          | newPassword is too common; choose one that is harder to guess",
            "ali.valiyev@uni.edu| newPassword must not be your email address",
            "Ali.Valiyev        | newPassword must not be your email address",
    })
    void refused(String password, String message) {
        assertThatThrownBy(() -> InputValidation.requireNewPassword(password, "newPassword", "ali.valiyev@uni.edu"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage(message);
    }

    @ParameterizedTest
    @CsvSource({"correct-horse-battery", "Valiyev-2026!", "8chars!!"})
    void accepted(String password) {
        assertThat(InputValidation.requireNewPassword(password, "newPassword", "ali.valiyev@uni.edu")).isEqualTo(password);
    }
}
