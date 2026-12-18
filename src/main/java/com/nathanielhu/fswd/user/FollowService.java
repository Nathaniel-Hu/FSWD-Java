package com.nathanielhu.fswd.user;

import java.util.List;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Following and unfollowing. Both can be repeated safely, e.g. from a page that was shown before
 * the state changed in another tab: following twice or unfollowing someone who isn't followed
 * just leaves things as they are. SecurityConfig requires a login for the pages that use this.
 */
@Service
public class FollowService {

    private final FollowRepository follows;
    private final UserAccountRepository accounts;
    private final BlockRepository blocks;

    public FollowService(FollowRepository follows, UserAccountRepository accounts, BlockRepository blocks) {
        this.follows = follows;
        this.accounts = accounts;
        this.blocks = blocks;
    }

    /** The usernames the user follows. */
    public Set<String> followedBy(String username) {
        return follows.findFollowedUsernames(username);
    }

    /**
     * The public profiles of the people the user follows, by username. Unlike the feed, everyone is
     * listed, even with nothing public but a username: the user chose to follow them.
     */
    @Transactional(readOnly = true) // The tags are only read while the transaction is open
    public List<PublicProfile> followingProfiles(String username) {
        return follows.findFollowed(username).stream().map(PublicProfile::of).toList();
    }

    /** The public profiles of the people who follow the user, by username. Everyone is listed. */
    @Transactional(readOnly = true)
    public List<PublicProfile> followerProfiles(String username) {
        return follows.findFollowers(username).stream().map(PublicProfile::of).toList();
    }

    /**
     * Makes the user follow someone else. Nobody can follow themselves, someone they've blocked,
     * someone who has blocked them, or an account that doesn't exist (or isn't confirmed yet, so isn't
     * listed): those are ignored.
     */
    public void follow(String username, String toFollow) {
        String target = UserAccount.normalize(toFollow);
        if (target.equals(username) || follows.existsByFollowerUsernameAndFollowedUsername(username, target)
                || blocks.existsByBlockerUsernameAndBlockedUsername(username, target)
                || blocks.existsByBlockerUsernameAndBlockedUsername(target, username)) {
            return;
        }
        UserAccount follower = accounts.findByUsername(username).orElse(null);
        UserAccount followed = accounts.findByUsername(target).filter(a -> !a.isAwaitingConfirmation()).orElse(null);
        if (follower == null || followed == null) {
            return;
        }
        try {
            follows.saveAndFlush(new Follow(follower, followed));
        } catch (DataIntegrityViolationException e) {
            // Followed in another tab since the check above; the unique constraint caught it
        }
    }

    @Transactional
    public void unfollow(String username, String followed) {
        follows.deleteByFollowerUsernameAndFollowedUsername(username, UserAccount.normalize(followed));
    }
}
