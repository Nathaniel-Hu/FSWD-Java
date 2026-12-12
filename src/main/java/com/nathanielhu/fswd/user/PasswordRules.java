package com.nathanielhu.fswd.user;

import java.nio.charset.StandardCharsets;

import org.springframework.validation.Errors;

/** What a new password must look like, shared by the sign-up and set-a-new-password forms. */
final class PasswordRules {

    private static final int MIN_LENGTH = 8;

    // bcrypt only uses the first 72 bytes of a password, so longer ones are refused
    private static final int MAX_BYTES = 72;

    private PasswordRules() {
    }

    /** Adds an error to the form's "password" or "confirmPassword" field if something is wrong. */
    static void check(String password, String confirmPassword, Errors errors) {
        if (password == null || password.length() < MIN_LENGTH) {
            errors.rejectValue("password", "tooShort", "Use at least " + MIN_LENGTH + " characters.");
        } else if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            errors.rejectValue("password", "tooLong", "Use a shorter password (at most 72 characters).");
        } else if (!password.equals(confirmPassword)) {
            errors.rejectValue("confirmPassword", "mismatch", "The passwords don't match.");
        }
    }
}
