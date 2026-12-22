package com.nathanielhu.fswd.user;

import java.time.Instant;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates accounts, and looks them up for Spring Security: having a {@link UserDetailsService}
 * is what makes both the login form and Basic auth check the database. Spring Security then
 * compares the password with the stored hash itself.
 */
@Service
public class UserAccountService implements UserDetailsService {

    private final UserAccountRepository repository;
    private final PasswordEncoder passwordEncoder;

    public UserAccountService(UserAccountRepository repository, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        return repository.findByUsername(UserAccount.normalize(username))
                .map(account -> User.withUsername(account.getUsername())
                        .password(account.getPasswordHash())
                        .roles(account.getRole().name())
                        // Spring Security refuses disabled users, even with the right password
                        .disabled(account.isAwaitingConfirmation())
                        .build())
                .orElseThrow(() -> new UsernameNotFoundException("No such user"));
    }

    UserAccount find(String username) {
        return repository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("No such user"));
    }

    public enum SignupResult { CREATED, USERNAME_TAKEN, EMAIL_TAKEN }

    /**
     * Creates a regular (never admin) account that can't log in until its email is confirmed.
     *
     * <p>A username whose owner never confirmed it can be used again once the link has expired.
     * The same person (with the same password) can do so right away, to correct a mistyped email.
     */
    public SignupResult signUp(String username, String email, String password) {
        UserAccount existing = repository.findByUsername(UserAccount.normalize(username)).orElse(null);
        if (existing != null && !canBeReplaced(existing, password)) {
            return SignupResult.USERNAME_TAKEN;
        }
        if (repository.existsByEmail(UserAccount.normalize(email))) {
            return SignupResult.EMAIL_TAKEN;
        }
        String hash = passwordEncoder.encode(password);
        UserAccount account = existing;
        if (account == null) {
            account = UserAccount.awaitingConfirmation(username, hash, email);
        } else {
            account.setPasswordHash(hash);
            account.setPendingEmail(email);
        }
        try {
            repository.saveAndFlush(account);
            return SignupResult.CREATED;
        } catch (DataIntegrityViolationException e) {
            // Someone else took the name since the check above; the unique column caught it
            return SignupResult.USERNAME_TAKEN;
        }
    }

    private boolean canBeReplaced(UserAccount account, String password) {
        if (!account.isAwaitingConfirmation()) {
            return false;
        }
        Instant expiresAt = account.getEmailTokenExpiresAt();
        boolean linkExpired = expiresAt != null && expiresAt.isBefore(Instant.now());
        return linkExpired || passwordEncoder.matches(password, account.getPasswordHash());
    }

    /** What other people may see of this user: nothing marked "Make private". */
    @Transactional(readOnly = true) // The tags are only read while the transaction is open
    public PublicProfile publicProfile(String username) {
        return PublicProfile.of(find(username));
    }

    /**
     * Everyone else's public profile, by username. People who filled in nothing, or made it all
     * private, are left out: having an account isn't a reason to be listed.
     */
    @Transactional(readOnly = true)
    public List<PublicProfile> otherPublicProfiles(String username) {
        return repository.findByAwaitingConfirmationFalseOrderByUsername().stream()
                .filter(account -> !account.getUsername().equals(username))
                .map(PublicProfile::of)
                .filter(PublicProfile::hasDetails)
                .toList();
    }

    @Transactional
    void updateProfile(String username, ProfileForm profile) {
        find(username).setProfile(profile); // Saved when the transaction ends
    }

    /** The user's tags, in order, read while the database connection is still open. */
    @Transactional(readOnly = true)
    List<String> tags(String username) {
        return List.copyOf(find(username).getTags());
    }

    @Transactional
    void updateSearchable(String username, boolean usernameSearchable, boolean tagsSearchable) {
        find(username).setSearchable(usernameSearchable, tagsSearchable); // Saved when the transaction ends
    }

    @Transactional
    void updateTagsPrivate(String username, boolean tagsPrivate) {
        find(username).setTagsPrivate(tagsPrivate); // Saved when the transaction ends
    }

    // NOT_FOUND: the tag to change was changed or deleted in the meantime, e.g. in another tab
    enum TagResult { SAVED, DUPLICATE, TOO_MANY, NOT_FOUND }

    @Transactional
    TagResult addTag(String username, String tag) {
        UserAccount account = find(username);
        if (account.hasTag(tag)) {
            return TagResult.DUPLICATE;
        }
        if (account.getTags().size() >= UserAccount.TAGS_MAX) {
            return TagResult.TOO_MANY;
        }
        account.addTag(tag);
        return TagResult.SAVED;
    }

    /** Changes one of the user's tags. Changing only its case (java to Java) is allowed. */
    @Transactional
    TagResult replaceTag(String username, String oldTag, String newTag) {
        UserAccount account = find(username);
        if (!account.hasTag(oldTag)) {
            return TagResult.NOT_FOUND;
        }
        if (!newTag.equalsIgnoreCase(oldTag) && account.hasTag(newTag)) {
            return TagResult.DUPLICATE;
        }
        account.replaceTag(oldTag, newTag);
        return TagResult.SAVED;
    }

    /** Deletes one of the user's tags. A tag that's already gone is left at that. */
    @Transactional
    void removeTag(String username, String tag) {
        UserAccount account = find(username);
        if (account.hasTag(tag)) {
            account.removeTag(tag);
        }
    }

    enum EmailChangeResult { CONFIRMATION_NEEDED, WRONG_PASSWORD, EMAIL_TAKEN, TOO_SOON }

    /** Starts adding or changing a user's email; it takes effect when the new address is confirmed. */
    @Transactional
    EmailChangeResult changeEmail(String username, String email, String currentPassword) {
        UserAccount account = find(username);
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, account.getPasswordHash())) {
            return EmailChangeResult.WRONG_PASSWORD;
        }
        if (repository.existsByEmail(UserAccount.normalize(email))) {
            return EmailChangeResult.EMAIL_TAKEN;
        }
        if (LinkTokens.sentRecently(account.getEmailTokenExpiresAt(), EmailConfirmationService.LIFETIME)) {
            return EmailChangeResult.TOO_SOON;
        }
        account.setPendingEmail(email);
        return EmailChangeResult.CONFIRMATION_NEEDED;
    }
}
