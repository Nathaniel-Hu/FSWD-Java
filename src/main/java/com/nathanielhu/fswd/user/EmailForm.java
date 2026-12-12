package com.nathanielhu.fswd.user;

/** The account page's form for adding or changing the email address. */
public record EmailForm(@ValidEmail String email, String currentPassword) {

    public EmailForm {
        email = (email == null) ? null : email.strip();
    }

    // A record's default toString would put the password in logs and error messages
    @Override
    public String toString() {
        return "EmailForm[]";
    }
}
