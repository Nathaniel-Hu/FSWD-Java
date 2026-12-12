package com.nathanielhu.fswd.user;

/** What's needed to email someone a link for setting a new password. The token is secret. */
record PasswordLink(String email, String username, String token) {

    // A record's default toString would put the token in logs
    @Override
    public String toString() {
        return "PasswordLink[username=" + username + "]";
    }
}
