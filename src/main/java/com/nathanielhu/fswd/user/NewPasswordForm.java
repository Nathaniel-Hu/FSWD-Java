package com.nathanielhu.fswd.user;

/** The set-a-new-password form. The token comes from the emailed link; {@link Requirement} checks the rest. */
public record NewPasswordForm(String token, String password, String confirmPassword) {

    // A record's default toString would put the password and token in logs and error messages
    @Override
    public String toString() {
        return "NewPasswordForm[]";
    }
}
