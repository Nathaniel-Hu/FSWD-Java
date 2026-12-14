package com.nathanielhu.fswd.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * The random tokens in emailed links, for confirming an email address or setting a new password.
 *
 * <p>Only a hash of each token is stored, so someone who can read the database can't use it to
 * take over accounts. (A fast hash is fine here, unlike for passwords: a token is far too
 * random to guess.)
 */
final class LinkTokens {

    // Stops someone from flooding an inbox by asking for links over and over
    private static final Duration WAIT_BETWEEN_LINKS = Duration.ofMinutes(1);

    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private LinkTokens() {
    }

    static String create() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // Every Java version has SHA-256
        }
    }

    /** Whether the last link is too recent to send another. Its age follows from when it expires (null if none). */
    static boolean sentRecently(Instant expiresAt, Duration lifetime) {
        return expiresAt != null && expiresAt.minus(lifetime).plus(WAIT_BETWEEN_LINKS).isAfter(Instant.now());
    }
}
