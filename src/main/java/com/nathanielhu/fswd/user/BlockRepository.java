package com.nathanielhu.fswd.user;

import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Database access for who has blocked whom. */
public interface BlockRepository extends JpaRepository<Block, Long> {

    boolean existsByBlockerUsernameAndBlockedUsername(String blockerUsername, String blockedUsername);

    void deleteByBlockerUsernameAndBlockedUsername(String blockerUsername, String blockedUsername);

    @Query("select b.blocked.username from Block b where b.blocker.username = :username")
    Set<String> findBlockedUsernames(String username);

    @Query("select b.blocker.username from Block b where b.blocked.username = :username")
    Set<String> findBlockerUsernames(String username);

    @Query("select b.blocked from Block b where b.blocker.username = :username order by b.blocked.username")
    List<UserAccount> findBlocked(String username);
}
