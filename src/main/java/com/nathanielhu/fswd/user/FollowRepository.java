package com.nathanielhu.fswd.user;

import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Database access for who follows whom. */
public interface FollowRepository extends JpaRepository<Follow, Long> {

    boolean existsByFollowerUsernameAndFollowedUsername(String followerUsername, String followedUsername);

    void deleteByFollowerUsernameAndFollowedUsername(String followerUsername, String followedUsername);

    @Query("select f.followed from Follow f where f.follower.username = :username order by f.followed.username")
    List<UserAccount> findFollowed(String username);

    @Query("select f.follower from Follow f where f.followed.username = :username order by f.follower.username")
    List<UserAccount> findFollowers(String username);

    @Query("select f.followed.username from Follow f where f.follower.username = :username")
    Set<String> findFollowedUsernames(String username);
}
