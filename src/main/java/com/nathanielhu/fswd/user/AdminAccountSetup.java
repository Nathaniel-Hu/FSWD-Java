package com.nathanielhu.fswd.user;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * Makes the database match the admin login in application.properties each time the app starts:
 *
 * <ul>
 *   <li>The admin account is created if it doesn't exist.</li>
 *   <li>If ADMIN_PASSWORD is set, it becomes the admin's password. Changing it and restarting
 *       is how to change or recover the password.</li>
 *   <li>If it isn't set, a new admin gets a random password, printed in the log that one time.</li>
 *   <li>There is one admin: after changing ADMIN_USERNAME, the old one becomes a regular user.</li>
 * </ul>
 */
@Component
class AdminAccountSetup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminAccountSetup.class);

    private final UserAccountRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String configuredPassword;

    AdminAccountSetup(UserAccountRepository repository, PasswordEncoder passwordEncoder,
            @Value("${admin.username}") String username, @Value("${admin.password}") String configuredPassword) {
        Assert.hasText(username, "admin.username must not be empty");
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.username = UserAccount.normalize(username);
        this.configuredPassword = configuredPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (UserAccount other : repository.findByRole(Role.ADMIN)) {
            if (!other.getUsername().equals(username)) {
                log.warn("'{}' is no longer the configured admin, so it is now a regular user", other.getUsername());
                other.setRole(Role.USER);
            }
        }

        UserAccount admin = repository.findByUsername(username).orElse(null);
        boolean isAlreadyAdmin = admin != null && admin.getRole() == Role.ADMIN;
        if (isAlreadyAdmin && (configuredPassword.isEmpty()
                || passwordEncoder.matches(configuredPassword, admin.getPasswordHash()))) {
            return;
        }

        // An existing regular user always gets a new password here too. Otherwise whoever
        // signed up with this name would become the admin with a password they know.
        String password = configuredPassword;
        if (password.isEmpty()) {
            password = UUID.randomUUID().toString();
            log.warn("Created admin '{}' with password: {} (shown only once; set ADMIN_PASSWORD to choose your own)",
                    username, password);
        }
        String hash = passwordEncoder.encode(password);
        if (admin == null) {
            repository.save(new UserAccount(username, hash, Role.ADMIN));
        } else {
            admin.setPasswordHash(hash);
            admin.setRole(Role.ADMIN);
        }
    }
}
