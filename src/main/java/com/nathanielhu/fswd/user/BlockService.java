package com.nathanielhu.fswd.user;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Blocking and unblocking. The people a user blocks are left out of their Feed, Followers and
 * Following, and are listed on their Blocked tab instead. The blocker can't be seen by the person
 * they blocked on any tab (see {@link #hiddenFrom}), and they can't follow each other. Unblocking
 * someone resets any following between the two. Both can be repeated safely, e.g. from a page that
 * was shown before the state changed in another tab. SecurityConfig requires a login for the pages
 * that use this.
 */
@Service
public class BlockService {

    private final BlockRepository blocks;
    private final FollowRepository follows;
    private final UserAccountRepository accounts;

    public BlockService(BlockRepository blocks, FollowRepository follows, UserAccountRepository accounts) {
        this.blocks = blocks;
        this.follows = follows;
        this.accounts = accounts;
    }

    /** The usernames the user has blocked. */
    public Set<String> blockedBy(String username) {
        return blocks.findBlockedUsernames(username);
    }

    /** The usernames of the people who have blocked the user. */
    public Set<String> blockersOf(String username) {
        return blocks.findBlockerUsernames(username);
    }

    /**
     * Whose profiles the user shouldn't see on the Feed, Followers and Following tabs: the people
     * they blocked (those are on the Blocked tab) and the people who blocked them.
     */
    public Set<String> hiddenFrom(String username) {
        Set<String> hidden = new HashSet<>(blockedBy(username));
        hidden.addAll(blockersOf(username));
        return hidden;
    }

    /**
     * The public profiles of the people the user has blocked, by username. Everyone is listed, even
     * with nothing public but a username: the user needs to be able to find them to unblock them.
     */
    @Transactional(readOnly = true) // The tags are only read while the transaction is open
    public List<PublicProfile> blockedProfiles(String username) {
        return blocks.findBlocked(username).stream().map(PublicProfile::of).toList();
    }

    /** Makes the user block someone else. Nobody can block themselves or an account that doesn't exist. */
    public void block(String username, String toBlock) {
        String target = UserAccount.normalize(toBlock);
        if (target.equals(username) || blocks.existsByBlockerUsernameAndBlockedUsername(username, target)) {
            return;
        }
        UserAccount blocker = accounts.findByUsername(username).orElse(null);
        UserAccount blocked = accounts.findByUsername(target).orElse(null);
        if (blocker == null || blocked == null) {
            return;
        }
        try {
            blocks.saveAndFlush(new Block(blocker, blocked));
        } catch (DataIntegrityViolationException e) {
            // Blocked in another tab since the check above; the unique constraint caught it
        }
    }

    /**
     * Unblocks someone, and resets any following between the two, whoever followed whom. That
     * only happens if the user had blocked them: unblocking someone who isn't blocked changes nothing.
     */
    @Transactional
    public void unblock(String username, String blocked) {
        String target = UserAccount.normalize(blocked);
        if (!blocks.existsByBlockerUsernameAndBlockedUsername(username, target)) {
            return;
        }
        blocks.deleteByBlockerUsernameAndBlockedUsername(username, target);
        follows.deleteByFollowerUsernameAndFollowedUsername(username, target);
        follows.deleteByFollowerUsernameAndFollowedUsername(target, username);
    }
}
