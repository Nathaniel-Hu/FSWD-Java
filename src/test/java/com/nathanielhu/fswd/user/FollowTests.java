package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** The Follow and Unfollow buttons on the profile cards in the Discover feed. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Accounts and follows created by a test are removed afterwards
class FollowTests {

    private static final String FOLLOW_BOB = "action=\"/discover/follow\"";
    private static final String UNFOLLOW_BOB = "action=\"/discover/unfollow\"";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    @Autowired
    private FollowService follows;

    @BeforeEach
    void createUsers() {
        // Everyone has a tag, so they're listed in the feed
        for (String name : new String[] { "alice", "bob", "carol" }) {
            var account = new UserAccount(name, "{noop}unused", Role.USER);
            account.addTag("Java");
            repository.saveAndFlush(account);
        }
    }

    private ResultActions follow(String username, String target) throws Exception {
        return mockMvc.perform(post("/discover/follow").with(user(username)).with(csrf()).param("username", target));
    }

    private ResultActions unfollow(String username, String target) throws Exception {
        return mockMvc.perform(post("/discover/unfollow").with(user(username)).with(csrf())
                .param("username", target));
    }

    @Test
    void everyOtherCardHasAFollowButtonButTheUsersOwnDoesNot() throws Exception {
        mockMvc.perform(get("/discover").with(user("alice")))
                .andExpect(content().string(stringContainsInOrder(
                        "id=\"profile-bob\"", FOLLOW_BOB, "name=\"username\" value=\"bob\"", ">Follow</button>",
                        "id=\"profile-carol\"", FOLLOW_BOB, "name=\"username\" value=\"carol\"", ">Follow</button>")))
                .andExpect(content().string(not(containsString("id=\"profile-alice\""))))
                .andExpect(content().string(not(containsString(UNFOLLOW_BOB))));
    }

    @Test
    void followingSomeoneTurnsTheirButtonIntoUnfollowAndOnlyTheirs() throws Exception {
        follow("alice", "bob").andExpect(redirectedUrl("/discover#profile-bob"));

        assertThat(follows.followedBy("alice")).containsExactly("bob");
        mockMvc.perform(get("/discover").with(user("alice")))
                .andExpect(content().string(stringContainsInOrder(
                        "id=\"profile-bob\"", UNFOLLOW_BOB, "name=\"username\" value=\"bob\"", ">Unfollow</button>",
                        "id=\"profile-carol\"", FOLLOW_BOB, ">Follow</button>")));
    }

    @Test
    void unfollowingBringsTheFollowButtonBack() throws Exception {
        follow("alice", "bob");
        unfollow("alice", "bob").andExpect(redirectedUrl("/discover#profile-bob"));

        assertThat(follows.followedBy("alice")).isEmpty();
        mockMvc.perform(get("/discover").with(user("alice")))
                .andExpect(content().string(not(containsString(UNFOLLOW_BOB))));
    }

    @Test
    void followingIsEachUsersOwnAndOneWay() throws Exception {
        follow("alice", "bob");

        assertThat(follows.followedBy("bob")).isEmpty();
        mockMvc.perform(get("/discover").with(user("bob")))
                .andExpect(content().string(not(containsString(UNFOLLOW_BOB))));
        mockMvc.perform(get("/discover").with(user("carol")))
                .andExpect(content().string(not(containsString(UNFOLLOW_BOB))));
    }

    @Test
    void followingOrUnfollowingTwiceChangesNothing() throws Exception {
        follow("alice", "bob");
        follow("alice", "bob").andExpect(redirectedUrl("/discover#profile-bob"));
        assertThat(follows.followedBy("alice")).containsExactly("bob");

        unfollow("alice", "bob");
        unfollow("alice", "bob").andExpect(redirectedUrl("/discover#profile-bob"));
        unfollow("alice", "carol"); // Never followed
        assertThat(follows.followedBy("alice")).isEmpty();
    }

    @Test
    void nobodyCanFollowThemselvesOrSomeoneWhoIsNotThere() throws Exception {
        follow("alice", "alice");
        follow("alice", "nobody");
        repository.saveAndFlush(UserAccount.awaitingConfirmation("dave", "{noop}unused", "dave@example.com"));
        follow("alice", "dave"); // Hasn't confirmed their email, so isn't listed either

        assertThat(follows.followedBy("alice")).isEmpty();
    }

    @Test
    void theUsernameIsMatchedWhateverItsCase() throws Exception {
        follow("alice", " BOB ").andExpect(redirectedUrl("/discover#profile-bob"));
        assertThat(follows.followedBy("alice")).containsExactly("bob");

        unfollow("alice", "Bob");
        assertThat(follows.followedBy("alice")).isEmpty();
    }

    @Test
    void aStrangeUsernameIsNeverPutInTheRedirectAddress() throws Exception {
        follow("alice", "https://evil.example/").andExpect(redirectedUrl("/discover"));
        unfollow("alice", "a\r\nLocation: x").andExpect(redirectedUrl("/discover"));
    }

    @Test
    void unfollowingOnlyRemovesTheUsersOwnFollow() throws Exception {
        follow("alice", "bob");
        follow("carol", "bob");
        unfollow("alice", "bob");

        assertThat(follows.followedBy("carol")).isEqualTo(Set.of("bob"));
    }

    @Test
    void followingNeedsALoginAndACsrfToken() throws Exception {
        mockMvc.perform(post("/discover/follow").with(csrf()).param("username", "bob"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/discover/follow").with(user("alice")).param("username", "bob"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/discover/unfollow").with(user("alice")).param("username", "bob"))
                .andExpect(status().isForbidden());

        assertThat(follows.followedBy("alice")).isEmpty();
    }

    @Test
    void followAndUnfollowButtonsAreOnlyOnTheFeedTab() throws Exception {
        follow("alice", "bob");

        for (String path : new String[] { "/discover/followers", "/discover/following" }) {
            mockMvc.perform(get(path).with(user("alice")))
                    .andExpect(content().string(not(containsString(FOLLOW_BOB))))
                    .andExpect(content().string(not(containsString(UNFOLLOW_BOB))));
        }
    }
}
