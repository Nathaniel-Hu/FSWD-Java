package com.nathanielhu.fswd.user;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.PrePersist;

import org.hibernate.annotations.ColumnDefault;

/**
 * Someone who can log in, stored as a row in the {@code user_account} table ("user" is a
 * reserved word in SQL). Only a hash of the password is stored, never the password itself.
 */
@Entity
public class UserAccount {

    static final int EMAIL_MAX = 254; // The longest address email allows
    static final int NAME_MAX = 50;
    static final int LOCATION_MAX = 100;
    static final int LINK_MAX = 200;
    static final int TAG_MAX = 30;
    static final int TAGS_MAX = 20; // How many tags one user can have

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

    // The optional profile, filled in on the account page. Null when left empty.
    @Column(length = NAME_MAX)
    private String firstName;

    @Column(length = NAME_MAX)
    private String lastName;

    @Column(length = LOCATION_MAX)
    private String location;

    // The name and location in Traditional Chinese, shown instead of the ones above to people viewing the site in
    // Traditional Chinese (see PublicProfile). Each is private when the field above is.
    @Column(length = NAME_MAX)
    private String firstNameZh;

    @Column(length = NAME_MAX)
    private String lastNameZh;

    @Column(length = LOCATION_MAX)
    private String locationZh;

    @Column(length = LINK_MAX)
    private String linkedinUrl;

    @Column(length = LINK_MAX)
    private String githubUrl;

    // Which profile fields the user doesn't want shown to others. PublicProfile
    // leaves these out. The default is for accounts from before these columns existed.
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean firstNamePrivate;

    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean lastNamePrivate;

    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean locationPrivate;

    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean linkedinPrivate;

    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean githubPrivate;

    // Private unless the user chooses otherwise (the others aren't): everyone has to give an email
    // to sign up, so having one doesn't mean they want it shown.
    @Column(nullable = false)
    @ColumnDefault("true")
    private boolean emailPrivate = true;

    // Short labels the user adds about themselves, like skills or interests, in the order they were
    // added. They're in their own table (one row per tag), which is only read when they're needed,
    // so read them inside a transaction (see UserAccountService.tags). No two differ only in case.
    @ElementCollection
    @CollectionTable(name = "user_account_tag", joinColumns = @JoinColumn(name = "user_account_id"))
    @OrderColumn(name = "position")
    @Column(name = "tag", nullable = false, length = TAG_MAX)
    private List<String> tags = new ArrayList<>();

    // Whether the user wants all of their tags kept from other people, like the profile fields above.
    // One setting for every tag. The default is for accounts from before this column existed.
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean tagsPrivate;

    // Whether other people may find the user on the Discover page by searching for their username, and
    // by searching for their tags. Both are on unless the user turns them off. Tags that are private
    // are never found, whatever this says. The defaults are for accounts from before these columns existed.
    @Column(name = "searchable", nullable = false)
    @ColumnDefault("true")
    private boolean usernameSearchable = true;

    @Column(nullable = false)
    @ColumnDefault("true")
    private boolean tagsSearchable = true;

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

    /** Replaces the whole profile: fields that are null in the form are cleared. */
    void setProfile(ProfileForm profile) {
        firstName = profile.firstName();
        lastName = profile.lastName();
        location = profile.location();
        firstNameZh = profile.firstNameZh();
        lastNameZh = profile.lastNameZh();
        locationZh = profile.locationZh();
        linkedinUrl = profile.linkedinUrl();
        githubUrl = profile.githubUrl();
        firstNamePrivate = profile.firstNamePrivate();
        lastNamePrivate = profile.lastNamePrivate();
        locationPrivate = profile.locationPrivate();
        linkedinPrivate = profile.linkedinPrivate();
        githubPrivate = profile.githubPrivate();
        emailPrivate = profile.emailPrivate();
    }

    void setSearchable(boolean usernameSearchable, boolean tagsSearchable) {
        this.usernameSearchable = usernameSearchable;
        this.tagsSearchable = tagsSearchable;
    }

    void setTagsPrivate(boolean tagsPrivate) {
        this.tagsPrivate = tagsPrivate;
    }

    void makeRegularUser() {
        role = Role.USER;
    }

    /** Whether the user has this tag, ignoring case. */
    boolean hasTag(String tag) {
        return indexOfTag(tag) >= 0;
    }

    /** Adds a tag at the end. UserAccountService checks it isn't there already. */
    void addTag(String tag) {
        tags.add(tag);
    }

    /** Changes a tag the user has (found ignoring case), keeping its place in the list. */
    void replaceTag(String oldTag, String newTag) {
        tags.set(indexOfTag(oldTag), newTag);
    }

    /** Removes a tag the user has (found ignoring case). */
    void removeTag(String tag) {
        tags.remove(indexOfTag(tag));
    }

    private int indexOfTag(String tag) {
        for (int i = 0; i < tags.size(); i++) {
            if (tags.get(i).equalsIgnoreCase(tag)) {
                return i;
            }
        }
        return -1;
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

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getLocation() {
        return location;
    }

    public String getFirstNameZh() {
        return firstNameZh;
    }

    public String getLastNameZh() {
        return lastNameZh;
    }

    public String getLocationZh() {
        return locationZh;
    }

    public String getLinkedinUrl() {
        return linkedinUrl;
    }

    public String getGithubUrl() {
        return githubUrl;
    }

    public boolean isFirstNamePrivate() {
        return firstNamePrivate;
    }

    public boolean isLastNamePrivate() {
        return lastNamePrivate;
    }

    public boolean isLocationPrivate() {
        return locationPrivate;
    }

    public boolean isLinkedinPrivate() {
        return linkedinPrivate;
    }

    public boolean isGithubPrivate() {
        return githubPrivate;
    }

    public boolean isEmailPrivate() {
        return emailPrivate;
    }

    public boolean isUsernameSearchable() {
        return usernameSearchable;
    }

    public boolean isTagsSearchable() {
        return tagsSearchable;
    }

    public boolean isTagsPrivate() {
        return tagsPrivate;
    }

    /** The user's tags, in order. Can't be changed through this list: use addTag and the others. */
    public List<String> getTags() {
        return Collections.unmodifiableList(tags);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
