package com.nathanielhu.fswd.user;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** The fields of the sign-up form. The passwords are checked by PasswordRules. */
public record SignupForm(
        @NotNull(message = "Enter a username.")
        @Pattern(regexp = "[A-Za-z0-9_-]{3,30}",
                message = "Use 3 to 30 letters, numbers, hyphens or underscores.")
        String username,

        @ValidEmail String email,
        String password,
        String confirmPassword) {

    public SignupForm {
        username = (username == null) ? null : username.strip();
        email = (email == null) ? null : email.strip();
    }

    // A record's default toString would put the password in logs and error messages
    @Override
    public String toString() {
        return "SignupForm[username=" + username + "]";
    }
}
