package com.nathanielhu.fswd.user;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates and checks the emailed links that confirm an email address, at sign-up and when a user
 * changes their address. Until then it's only the account's "pending" email: a new user can't
 * log in yet, and an existing user keeps their old address.
 */
@Service
public class EmailConfirmationService {

    static final Duration LIFETIME = Duration.ofHours(24);

    private final UserAccountRepository repository;

    public EmailConfirmationService(UserAccountRepository repository) {
        this.repository = repository;
    }

    /** A new link for this user's pending email, or empty if there's nothing to confirm or it must wait. */
    @Transactional
    Optional<EmailedLink> createLink(String username) {
        return repository.findByUsername(UserAccount.normalize(username))
                .filter(account -> account.getPendingEmail() != null)
                .filter(account -> !LinkTokens.sentRecently(account.getEmailTokenExpiresAt(), LIFETIME))
                .map(account -> {
                    String token = LinkTokens.create();
                    account.setEmailToken(LinkTokens.hash(token), Instant.now().plus(LIFETIME));
                    return new EmailedLink(account.getPendingEmail(), account.getUsername(), token);
                });
    }

    /** The email address this user still has to confirm, if any. */
    @Transactional(readOnly = true)
    public Optional<String> findPendingEmail(String username) {
        return repository.findByUsername(UserAccount.normalize(username)).map(UserAccount::getPendingEmail);
    }

    /** The account a link belongs to, or empty if the link doesn't work (any more). Doesn't use it up. */
    @Transactional(readOnly = true)
    public Optional<UserAccount> find(String token) {
        if (token == null) {
            return Optional.empty();
        }
        return repository.findByEmailTokenHash(LinkTokens.hash(token))
                .filter(account -> account.getEmailTokenExpiresAt().isAfter(Instant.now()));
    }

    /**
     * Makes the pending email the account's email, and uses up the link. Returns false if the link
     * doesn't work, or if another account has confirmed the same address in the meantime.
     */
    @Transactional
    public boolean confirm(String token) {
        UserAccount account = find(token).orElse(null);
        if (account == null) {
            return false;
        }
        boolean isTaken = repository.findByEmail(account.getPendingEmail())
                .filter(other -> !other.getId().equals(account.getId()))
                .isPresent();
        if (isTaken) {
            return false;
        }
        account.confirmPendingEmail();
        return true;
    }
}
