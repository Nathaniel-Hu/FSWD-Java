package com.nathanielhu.fswd.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates and checks the emailed links for setting a new password. Each link contains a random
 * token that works once, for 30 minutes. A user has at most one working link: a new one
 * replaces the last.
 *
 * <p>Only a hash of the token is stored, so someone who can read the database can't use it to
 * take over accounts. (A fast hash is fine here, unlike for passwords: a token is far too
 * random to guess.)
 *
 * <p>The admin can't use these links, because the admin's password comes from ADMIN_PASSWORD
 * (see AdminAccountSetup), which would undo the change at the next restart.
 */
@Service
public class PasswordLinkService {

    static final Duration LIFETIME = Duration.ofMinutes(30);

    // Stops someone from flooding a user's inbox by asking for links over and over
    private static final Duration WAIT_BETWEEN_LINKS = Duration.ofMinutes(1);

    private static final int TOKEN_BYTES = 32;

    private final SecureRandom random = new SecureRandom();
    private final UserAccountRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final SessionRegistry sessions;

    public PasswordLinkService(UserAccountRepository repository, PasswordEncoder passwordEncoder,
            SessionRegistry sessions) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
    }

    /** A new link for the account with this email, or empty if there is none or it must wait. */
    @Transactional
    Optional<PasswordLink> createForEmail(String email) {
        return repository.findByEmail(UserAccount.normalize(email)).flatMap(this::create);
    }

    /** A new link for this user, or empty if they have no email address or must wait. */
    @Transactional
    Optional<PasswordLink> createForUsername(String username) {
        return repository.findByUsername(username).flatMap(this::create);
    }

    private Optional<PasswordLink> create(UserAccount account) {
        Instant now = Instant.now();
        Instant lastExpiry = account.getPasswordTokenExpiresAt();
        boolean sentRecently = lastExpiry != null
                && lastExpiry.minus(LIFETIME).plus(WAIT_BETWEEN_LINKS).isAfter(now);
        if (account.getEmail() == null || account.getRole() == Role.ADMIN || sentRecently) {
            return Optional.empty();
        }

        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        account.setPasswordToken(hash(token), now.plus(LIFETIME));
        return Optional.of(new PasswordLink(account.getEmail(), account.getUsername(), token));
    }

    /** Whether the token from a link still works. Doesn't use it up: email apps may open links to scan them. */
    @Transactional(readOnly = true)
    public boolean isValid(String token) {
        return find(token).isPresent();
    }

    /**
     * Sets the new password, uses up the token and logs the user out everywhere, so anyone who
     * knew the old password is locked out. Returns false if the token doesn't work (any more).
     */
    @Transactional
    public boolean setPassword(String token, String newPassword) {
        UserAccount account = find(token).orElse(null);
        if (account == null) {
            return false;
        }
        account.setPasswordHash(passwordEncoder.encode(newPassword));
        // Flush first, so the sessions only end if the new password was really saved
        repository.flush();

        // Spring Security compares users by username, so this matches the logged-in user
        var user = User.withUsername(account.getUsername()).password("").roles().build();
        sessions.getAllSessions(user, false).forEach(SessionInformation::expireNow);
        return true;
    }

    private Optional<UserAccount> find(String token) {
        if (token == null) {
            return Optional.empty();
        }
        return repository.findByPasswordTokenHash(hash(token))
                .filter(account -> account.getPasswordTokenExpiresAt().isAfter(Instant.now()))
                .filter(account -> account.getRole() != Role.ADMIN);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // Every Java version has SHA-256
        }
    }
}
