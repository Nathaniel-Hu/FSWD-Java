package com.nathanielhu.fswd.user;

import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Database access for who follows whom. */
public interface FollowRepository extends JpaRepository<Follow, Long> {

    boolean existsByFollowerUsernameAndFollowedUsername(String followerUsername, String followedUsername);

    void deleteByFollowerUsernameAndFollowedUsername(String followerUsername, String followedUsername);

    @Query("select f.followed.username from Follow f where f.follower.username = :username")
    Set<String> findFollowedUsernames(String username);
}
