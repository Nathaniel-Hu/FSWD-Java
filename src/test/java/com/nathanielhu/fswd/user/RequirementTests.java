package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.validation.Errors;
import org.springframework.validation.SimpleErrors;

class RequirementTests {

    private static Errors errorsFor(String username, String email, String password, String confirmPassword) {
        Errors errors = new SimpleErrors(new SignupForm(username, email, password, confirmPassword));
        Requirement.checkUsername(username, errors);
        Requirement.checkEmail(email, errors);
        Requirement.checkPassword(password, confirmPassword, errors);
        return errors;
    }

    private static String passwordError(String password) {
        Errors errors = errorsFor("alice", "alice@example.com", password, password);
        return errors.hasErrors() ? errors.getFieldError("password").getDefaultMessage() : null;
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Aa1!aaa          | 8 to 72 characters",
            "passw0rd!        | At least 1 uppercase letter",
            "PASSW0RD!        | At least 1 lowercase letter",
            "Password!        | At least 1 number",
            "Passw0rds        | At least 1 special character, like ! ? # or -",
            "Passw0rd é       | At least 1 special character, like ! ? # or -",
            "password         | At least 1 uppercase letter; At least 1 number; "
                    + "At least 1 special character, like ! ? # or -"
    })
    void passwordsMissingSomethingAreRefusedWithExactlyWhatIsMissing(String password, String missing) {
        assertThat(passwordError(password)).isEqualTo("Still needed: " + missing + ".");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Passw0rd!", "Aa1!aaaa", "Correct h0rse battery-staple", "Élan-vital7", "Пароль-123", "Passw0rd_"
    })
    void passwordsMeetingAllRequirementsAreAccepted(String password) {
        assertThat(passwordError(password)).isNull();
    }

    @Test
    void passwordsLongerThanBcryptCanHandleAreRefused() {
        assertThat(passwordError("Aa1!" + "a".repeat(68))).isNull();
        assertThat(passwordError("Aa1!" + "a".repeat(69))).contains("8 to 72 characters");
        // 44 characters, but 84 bytes
        assertThat(passwordError("Aa1!" + "é".repeat(40))).contains("Use a shorter password");
    }

    @Test
    void theTwoPasswordsMustBeTheSame() {
        assertThat(errorsFor("alice", "alice@example.com", "Passw0rd!", "Passw0rd?").getFieldErrors())
                .singleElement().satisfies(error -> assertThat(error.getField()).isEqualTo("confirmPassword"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "alice@example.com", "a.b+tag@mail.example.co.uk", "o'neil_1@ex-ample.org", "me@xn--bcher-kva.xn--p1ai"
    })
    void validEmailsAreAccepted(String email) {
        assertThat(errorsFor("alice", email, "Passw0rd!", "Passw0rd!").hasErrors()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "alice", "@example.com", "alice@", "alice@example", "alice@.com", "alice@example..com",
            "alice@example.c", "alice@-example.com", ".alice@example.com", "al..ice@example.com", "a b@example.com",
            "a@b@example.com", "alice@example.com,bob@example.com", "a@example.com\nBcc: b@example.com"
    })
    void invalidEmailsAreRefused(String email) {
        assertThat(errorsFor("alice", email, "Passw0rd!", "Passw0rd!").hasFieldErrors("email")).isTrue();
    }

    @Test
    void extremelyLongValuesAreRefusedWithoutTrouble() {
        Errors errors = errorsFor("a".repeat(1_000_000), "a.".repeat(500_000) + "@example.com",
                "a".repeat(1_000_000), "");
        assertThat(errors.getFieldErrorCount()).isEqualTo(3);
    }

    @Test
    void missingValuesAreRefused() {
        assertThat(errorsFor(null, null, null, null).getFieldErrorCount()).isEqualTo(3);
    }

    @Test
    void usernames() {
        for (String valid : List.of("bob", "Alice_1-2", "a".repeat(30))) {
            assertThat(errorsFor(valid, "a@example.com", "Passw0rd!", "Passw0rd!").hasErrors()).isFalse();
        }
        for (String invalid : List.of("", "al", "a".repeat(31), "a<b>c", "two words", "élan")) {
            assertThat(errorsFor(invalid, "a@example.com", "Passw0rd!", "Passw0rd!").hasFieldErrors("username"))
                    .isTrue();
        }
    }
}
