package com.nathanielhu.fswd.user;

/** What's needed to email someone a link with a token (see LinkTokens). The token is secret. */
record EmailedLink(String email, String username, String token) {

    // A record's default toString would put the token in logs
    @Override
    public String toString() {
        return "EmailedLink[username=" + username + "]";
    }
}
