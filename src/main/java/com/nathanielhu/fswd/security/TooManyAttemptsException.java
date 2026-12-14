package com.nathanielhu.fswd.security;

import java.time.Duration;

import org.springframework.security.authentication.AccountStatusException;

/** A login that was refused without checking the password, after too many wrong ones. */
class TooManyAttemptsException extends AccountStatusException {

    private final Duration waitTime;

    TooManyAttemptsException(Duration waitTime) {
        super("Too many failed logins");
        this.waitTime = waitTime;
    }

    Duration waitTime() {
        return waitTime;
    }
}
