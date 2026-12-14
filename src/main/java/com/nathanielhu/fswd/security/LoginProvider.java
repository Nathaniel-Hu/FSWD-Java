package com.nathanielhu.fswd.security;

import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

import com.nathanielhu.fswd.limits.AttemptLimiter;

/**
 * Checks every login (the login page and Basic auth) against the database, with two differences
 * from Spring Security's standard way:
 *
 * <ul>
 *   <li>After too many wrong passwords from one IP address, logins from there are refused for a
 *       while, even with the right password (or guessing could simply go on). It's counted per
 *       address and not per username, because then anyone could lock the admin out on purpose.
 *       A successful login doesn't clear the count: an attacker could use their own account for that.</li>
 *   <li>Whether the account is disabled (email not confirmed yet) is checked after the password
 *       instead of before it, so only someone with the right password finds out.</li>
 * </ul>
 */
class LoginProvider extends DaoAuthenticationProvider {

    private final AttemptLimiter wrongPasswords;

    LoginProvider(UserDetailsService users, PasswordEncoder passwordEncoder, AttemptLimiter wrongPasswords) {
        super(users);
        this.wrongPasswords = wrongPasswords;
        setPasswordEncoder(passwordEncoder);
        setPreAuthenticationChecks(user -> { });
        setPostAuthenticationChecks(new AccountStatusUserDetailsChecker());
    }

    @Override
    public Authentication authenticate(Authentication login) {
        String ipAddress = (login.getDetails() instanceof WebAuthenticationDetails details)
                ? details.getRemoteAddress()
                : null;
        if (!wrongPasswords.tryAttempt(ipAddress)) {
            throw new TooManyAttemptsException(wrongPasswords.waitTime(ipAddress));
        }

        boolean wasWrong = false;
        try {
            return super.authenticate(login);
        } catch (BadCredentialsException e) { // Wrong password or unknown username
            wasWrong = true;
            throw e;
        } finally {
            if (!wasWrong) {
                wrongPasswords.giveBack(ipAddress);
            }
        }
    }
}
