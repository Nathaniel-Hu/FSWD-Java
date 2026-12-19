package com.nathanielhu.fswd.user;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * One user following another, stored as a row in the {@code user_follow} table. The unique
 * constraint means nobody can follow the same person twice, even from two tabs at once.
 */
@Entity
@Table(name = "user_follow", uniqueConstraints = @UniqueConstraint(columnNames = { "follower_id", "followed_id" }))
public class Follow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "follower_id", nullable = false, updatable = false)
    private UserAccount follower;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "followed_id", nullable = false, updatable = false)
    private UserAccount followed;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    // JPA needs a no-argument constructor to build objects from database rows
    protected Follow() {
    }

    Follow(UserAccount follower, UserAccount followed) {
        this.follower = follower;
        this.followed = followed;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public UserAccount getFollower() {
        return follower;
    }

    public UserAccount getFollowed() {
        return followed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
