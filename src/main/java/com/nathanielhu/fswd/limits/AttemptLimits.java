package com.nathanielhu.fswd.limits;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The site's limits, set by {@code limits.*} in application.properties. */
@Component
public class AttemptLimits {

    private final AttemptLimiter wrongPasswords;
    private final AttemptLimiter signups;

    public AttemptLimits(
            @Value("${limits.login.attempts}") int loginAttempts,
            @Value("${limits.login.period}") Duration loginPeriod,
            @Value("${limits.signup.attempts}") int signupAttempts,
            @Value("${limits.signup.period}") Duration signupPeriod) {
        wrongPasswords = new AttemptLimiter(loginAttempts, loginPeriod, Clock.systemUTC());
        signups = new AttemptLimiter(signupAttempts, signupPeriod, Clock.systemUTC());
    }

    /** Wrong passwords, wherever one is asked for: the login page, Basic auth and the account page. */
    public AttemptLimiter wrongPasswords() {
        return wrongPasswords;
    }

    /** Sign-ups, and other ways to have a confirmation email sent to an address someone typed in. */
    public AttemptLimiter signups() {
        return signups;
    }
}
