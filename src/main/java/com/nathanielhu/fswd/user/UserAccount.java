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

import org.hibernate.annotations.ColumnDefault;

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

    // Always lowercase too. Null for the admin, for accounts made before emails were asked for,
    // and for new accounts until the address is confirmed.
    @Column(unique = true, length = EMAIL_MAX)
    private String email;

    // A new address that still has to be confirmed. Not unique, so typing in someone else's
    // address doesn't stop them from signing up with it.
    @Column(length = EMAIL_MAX)
    private String pendingEmail;

    // True from signing up until the email is confirmed; the user can't log in until then.
    // The default is for accounts from before this column existed: those can still log in.
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean awaitingConfirmation;

    // The emailed link for confirming pendingEmail: a hash of its token, and when it stops
    // working. Both null when there's no link (see EmailConfirmationService).
    @Column(length = 64)
    private String emailTokenHash;

    private Instant emailTokenExpiresAt;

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

    /** An account that can log in right away. People who sign up get {@link #awaitingConfirmation} instead. */
    public UserAccount(String username, String passwordHash, Role role) {
        this.username = normalize(username);
        this.passwordHash = passwordHash;
        this.role = role;
    }

    /** A new regular user, who can't log in until the email address is confirmed. */
    static UserAccount awaitingConfirmation(String username, String passwordHash, String email) {
        UserAccount account = new UserAccount(username, passwordHash, Role.USER);
        account.awaitingConfirmation = true;
        account.setPendingEmail(email);
        return account;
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

    /** Also cancels any link that was sent to confirm another address. */
    void setPendingEmail(String email) {
        this.pendingEmail = normalize(email);
        setEmailToken(null, null);
    }

    /** Also cancels any link for setting a new password that was sent to the old address. */
    void confirmPendingEmail() {
        email = pendingEmail;
        pendingEmail = null;
        awaitingConfirmation = false;
        setEmailToken(null, null);
        setPasswordToken(null, null);
    }

    void setEmailToken(String hash, Instant expiresAt) {
        this.emailTokenHash = hash;
        this.emailTokenExpiresAt = expiresAt;
    }

    /** The admin doesn't need an email, so anything still to be confirmed is dropped. */
    void makeAdmin() {
        role = Role.ADMIN;
        awaitingConfirmation = false;
        pendingEmail = null;
        setEmailToken(null, null);
    }

    void setPasswordToken(String hash, Instant expiresAt) {
        this.passwordTokenHash = hash;
        this.passwordTokenExpiresAt = expiresAt;
    }

    void makeRegularUser() {
        role = Role.USER;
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

    public String getPendingEmail() {
        return pendingEmail;
    }

    public boolean isAwaitingConfirmation() {
        return awaitingConfirmation;
    }

    public Instant getEmailTokenExpiresAt() {
        return emailTokenExpiresAt;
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
