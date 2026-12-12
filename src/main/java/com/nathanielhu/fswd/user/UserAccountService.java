package com.nathanielhu.fswd.user;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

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
                        .build())
                .orElseThrow(() -> new UsernameNotFoundException("No such user"));
    }

    UserAccount find(String username) {
        return repository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("No such user"));
    }

    public enum SignupResult { CREATED, USERNAME_TAKEN, EMAIL_TAKEN }

    /** Creates a regular (never admin) account. */
    public SignupResult signUp(String username, String email, String password) {
        if (repository.existsByUsername(UserAccount.normalize(username))) {
            return SignupResult.USERNAME_TAKEN;
        }
        if (repository.existsByEmail(UserAccount.normalize(email))) {
            return SignupResult.EMAIL_TAKEN;
        }
        UserAccount account = new UserAccount(username, passwordEncoder.encode(password), Role.USER);
        account.setEmail(email);
        try {
            repository.saveAndFlush(account);
            return SignupResult.CREATED;
        } catch (DataIntegrityViolationException e) {
            // Someone else took one of them since the checks above; the unique columns caught it
            return repository.existsByUsername(account.getUsername())
                    ? SignupResult.USERNAME_TAKEN
                    : SignupResult.EMAIL_TAKEN;
        }
    }

    enum EmailChangeResult { CHANGED, WRONG_PASSWORD, EMAIL_TAKEN }

    /** Adds or changes a user's email address, if the current password is right. */
    EmailChangeResult changeEmail(String username, String email, String currentPassword) {
        UserAccount account = find(username);
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, account.getPasswordHash())) {
            return EmailChangeResult.WRONG_PASSWORD;
        }
        boolean isOwnEmail = UserAccount.normalize(email).equals(account.getEmail());
        if (!isOwnEmail && repository.existsByEmail(UserAccount.normalize(email))) {
            return EmailChangeResult.EMAIL_TAKEN;
        }
        account.setEmail(email);
        try {
            repository.saveAndFlush(account);
            return EmailChangeResult.CHANGED;
        } catch (DataIntegrityViolationException e) {
            return EmailChangeResult.EMAIL_TAKEN;
        }
    }
}
