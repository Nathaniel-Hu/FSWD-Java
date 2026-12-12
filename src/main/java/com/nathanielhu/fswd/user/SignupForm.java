package com.nathanielhu.fswd.user;

/** The fields of the sign-up form, checked by {@link Requirement}. */
public record SignupForm(String username, String email, String password, String confirmPassword) {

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
