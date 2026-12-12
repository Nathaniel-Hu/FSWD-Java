package com.nathanielhu.fswd.user;

import java.time.Instant;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;

/**
 * Someone who can log in, stored as a row in the {@code user_account} table ("user" is a
 * reserved word in SQL). Only a hash of the password is stored, never the password itself.
 */
@Entity
public class UserAccount {

    static final int EMAIL_MAX = 254; // The longest address email allows

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Always lowercase (see normalize), so nobody can sign up as "Admin" next to "admin"
    @Column(nullable = false, unique = true, length = 100)
    private String username;

    // Always lowercase too. Null for the admin, and for accounts made before emails were asked for.
    @Column(unique = true, length = EMAIL_MAX)
    private String email;

    // Starts with the algorithm, e.g. "{bcrypt}$2a$10$...", so it can be changed later
    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    // The emailed link for setting a new password: a hash of its token, and when it stops
    // working. Both null when there's no link (see PasswordLinkService).
    @Column(length = 64)
    private String passwordTokenHash;

    private Instant passwordTokenExpiresAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    // JPA needs a no-argument constructor to build objects from database rows
    protected UserAccount() {
    }

    public UserAccount(String username, String passwordHash, Role role) {
        this.username = normalize(username);
        this.passwordHash = passwordHash;
        this.role = role;
    }

    /** The form usernames and emails are stored and looked up in. */
    static String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    /** Also cancels any emailed link, so it can't be used (again) to change the password back. */
    void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
        setPasswordToken(null, null);
    }

    /** Also cancels any link that was sent to the old address. */
    void setEmail(String email) {
        this.email = normalize(email);
        setPasswordToken(null, null);
    }

    void setPasswordToken(String hash, Instant expiresAt) {
        this.passwordTokenHash = hash;
        this.passwordTokenExpiresAt = expiresAt;
    }

    void setRole(Role role) {
        this.role = role;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public Instant getPasswordTokenExpiresAt() {
        return passwordTokenExpiresAt;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
