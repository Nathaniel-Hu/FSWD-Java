package com.nathanielhu.fswd.user;

import java.util.List;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Blocking and unblocking. Blocking only affects the blocker's own pages: the people they block
 * are left out of their Feed, Followers and Following, and are listed on their Blocked tab
 * instead. Both can be repeated safely, e.g. from a page that was shown before the state changed
 * in another tab. SecurityConfig requires a login for the pages that use this.
 */
@Service
public class BlockService {

    private final BlockRepository blocks;
    private final UserAccountRepository accounts;

    public BlockService(BlockRepository blocks, UserAccountRepository accounts) {
        this.blocks = blocks;
        this.accounts = accounts;
    }

    /** The usernames the user has blocked. */
    public Set<String> blockedBy(String username) {
        return blocks.findBlockedUsernames(username);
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

    @Transactional
    public void unblock(String username, String blocked) {
        blocks.deleteByBlockerUsernameAndBlockedUsername(username, UserAccount.normalize(blocked));
    }
}
