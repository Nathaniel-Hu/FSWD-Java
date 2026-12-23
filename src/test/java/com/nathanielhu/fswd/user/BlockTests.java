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

import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** The Block button on the profile cards of the Discover tabs, and the Blocked tab with its Unblock buttons. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Accounts, follows and blocks created by a test are removed afterwards
class BlockTests {

    // The Block buttons of a page: the username each is for, and the tab it goes back to
    private static final Pattern BLOCK_FORM = Pattern.compile(
            "action=\"/discover/block\"[^>]*>\\s*<input type=\"hidden\" name=\"_csrf\"[^>]*>" // Added by Spring
                    + "\\s*<input type=\"hidden\" name=\"username\" value=\"(\\S+)\">"
                    + "\\s*<input type=\"hidden\" name=\"tab\" value=\"(\\S+)\">");
    private static final String UNBLOCK = "action=\"/discover/unblock\"";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    @Autowired
    private FollowService follows;

    @Autowired
    private BlockService blocks;

    @BeforeEach
    void createUsers() {
        // Everyone has a tag, so they're listed in the feed
        for (String name : new String[] { "alice", "bob", "carol" }) {
            var account = new UserAccount(name, "{noop}unused", Role.USER);
            account.addTag("Java");
            repository.saveAndFlush(account);
        }
    }

    private ResultActions block(String username, String target, String tab) throws Exception {
        var request = post("/discover/block").with(user(username)).with(csrf()).param("username", target);
        return mockMvc.perform(tab == null ? request : request.param("tab", tab));
    }

    private ResultActions unblock(String username, String target) throws Exception {
        return mockMvc.perform(post("/discover/unblock").with(user(username)).with(csrf())
                .param("username", target));
    }

    private String page(String path, String viewer) throws Exception {
        return mockMvc.perform(get(path).with(user(viewer))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    // "bob:feed" for each Block button on the page, in page order
    private List<String> blockButtons(String path, String viewer) throws Exception {
        return BLOCK_FORM.matcher(page(path, viewer)).results()
                .map(match -> match.group(1) + ":" + match.group(2)).toList();
    }

    // ---------- The Block button ----------

    @Test
    void everyOtherCardOnTheFeedFollowersAndFollowingTabsHasABlockButtonForItsTab() throws Exception {
        follows.follow("alice", "bob");
        follows.follow("alice", "carol");
        follows.follow("bob", "alice");
        follows.follow("carol", "alice");

        // Never alice's own card
        assertThat(blockButtons("/discover", "alice")).containsExactly("bob:feed", "carol:feed");
        assertThat(blockButtons("/discover/followers", "alice")).containsExactly("bob:followers", "carol:followers");
        assertThat(blockButtons("/discover/following", "alice")).containsExactly("bob:following", "carol:following");
    }

    @Test
    void tabsWithoutCardsHaveNoBlockButton() throws Exception {
        assertThat(blockButtons("/discover/followers", "alice")).isEmpty();
        assertThat(blockButtons("/discover/following", "alice")).isEmpty();
        assertThat(blockButtons("/discover/blocked", "alice")).isEmpty();
    }

    @Test
    void blockingSomeoneGoesBackToTheTabTheButtonWasOn() throws Exception {
        block("alice", "bob", "feed").andExpect(redirectedUrl("/discover"));
        block("alice", "carol", "followers").andExpect(redirectedUrl("/discover/followers"));
        unblock("alice", "bob");
        unblock("alice", "carol");
        block("alice", "bob", "following").andExpect(redirectedUrl("/discover/following"));
        // Anything else is the feed, and what the tab says is never put in the address
        block("alice", "carol", null).andExpect(redirectedUrl("/discover"));
        block("alice", "carol", "https://evil.example/").andExpect(redirectedUrl("/discover"));
    }

    @Test
    void blockedPeopleAreOnTheBlockedTabAndLeftOutOfTheOthers() throws Exception {
        follows.follow("alice", "bob");
        follows.follow("bob", "alice");
        follows.follow("alice", "carol");
        block("alice", "bob", "feed");

        assertThat(blocks.blockedBy("alice")).containsExactly("bob");
        for (String path : new String[] { "/discover", "/discover/followers", "/discover/following" }) {
            assertThat(page(path, "alice")).doesNotContain("<dd>bob</dd>");
        }
        assertThat(page("/discover/following", "alice")).contains("<dd>carol</dd>");
        assertThat(page("/discover", "alice")).contains("<dd>carol</dd>");
        mockMvc.perform(get("/discover/blocked").with(user("alice")))
                .andExpect(content().string(stringContainsInOrder("<h2>Blocked</h2>", "<dd>bob</dd>", "<li>Java</li>")))
                .andExpect(content().string(not(containsString("<dd>carol</dd>"))))
                .andExpect(content().string(not(containsString("You haven&#39;t blocked anyone."))));
    }

    @Test
    void aBlockOnlyAffectsThePeopleInvolved() throws Exception {
        block("alice", "bob", "feed");

        // carol sees both; bob only sees carol, and has blocked nobody (the block is alice's, not bob's)
        assertThat(page("/discover", "carol")).contains("<dd>alice</dd>").contains("<dd>bob</dd>");
        assertThat(page("/discover", "bob")).contains("<dd>carol</dd>").doesNotContain("<dd>alice</dd>");
        assertThat(blocks.blockedBy("bob")).isEmpty();
        assertThat(page("/discover/blocked", "bob")).contains("You haven&#39;t blocked anyone.");
    }

    @Test
    void blockedPeopleAreListedEvenWithNothingButAUsername() throws Exception {
        // Not in the feed (no tag), but alice can still find them to unblock them
        repository.saveAndFlush(new UserAccount("erin", "{noop}unused", Role.USER));
        block("alice", "erin", "feed");

        assertThat(page("/discover/blocked", "alice")).contains("<dd>erin</dd>");
    }

    @Test
    void blockingTwiceChangesNothingAndNobodyCanBlockThemselvesOrSomeoneNotThere() throws Exception {
        block("alice", "bob", "feed");
        block("alice", "bob", "feed").andExpect(redirectedUrl("/discover"));
        block("alice", "alice", "feed");
        block("alice", "nobody", "feed");

        assertThat(blocks.blockedBy("alice")).containsExactly("bob");
    }

    @Test
    void theUsernameIsMatchedWhateverItsCase() throws Exception {
        block("alice", " BOB ", "feed");
        assertThat(blocks.blockedBy("alice")).containsExactly("bob");

        unblock("alice", "Bob");
        assertThat(blocks.blockedBy("alice")).isEmpty();
    }

    @Test
    void aBlockedPersonCannotBeFollowedUntilUnblocked() throws Exception {
        block("alice", "bob", "feed");
        // Like a Follow button on a feed shown before the block, e.g. in another tab
        mockMvc.perform(post("/discover/follow").with(user("alice")).with(csrf()).param("username", "bob"));
        assertThat(follows.followedBy("alice")).isEmpty();

        unblock("alice", "bob");
        follows.follow("alice", "bob");
        assertThat(follows.followedBy("alice")).containsExactly("bob");
    }

    // ---------- Being blocked ----------

    @Test
    void aBlockedUserCannotSeeTheBlockerOnAnyTab() throws Exception {
        follows.follow("alice", "bob");
        follows.follow("bob", "alice");
        block("alice", "bob", "feed");

        // bob's Feed, Followers and Following all had alice before; the Blocked tab is where bob's blocks go
        for (String path : new String[] { "/discover", "/discover/followers", "/discover/following",
                "/discover/blocked" }) {
            assertThat(page(path, "bob")).doesNotContain("<dd>alice</dd>").doesNotContain("Block alice")
                    .doesNotContain("Unblock alice").doesNotContain("Unfollow alice");
        }
        // ...but carol, who wasn't blocked, still sees alice, and bob still sees carol
        assertThat(page("/discover", "carol")).contains("<dd>alice</dd>");
        assertThat(page("/discover", "bob")).contains("<dd>carol</dd>");
    }

    @Test
    void aBlockedUserCannotFollowTheBlockerEither() throws Exception {
        block("alice", "bob", "feed");
        // Like a Follow button on a feed shown before the block, e.g. in another tab
        mockMvc.perform(post("/discover/follow").with(user("bob")).with(csrf()).param("username", "alice"));

        assertThat(follows.followedBy("bob")).isEmpty();
    }

    @Test
    void aBlockedUserSeesTheBlockerAgainOnceUnblocked() throws Exception {
        block("alice", "bob", "feed");
        assertThat(page("/discover", "bob")).doesNotContain("<dd>alice</dd>");

        unblock("alice", "bob");
        assertThat(page("/discover", "bob")).contains("<dd>alice</dd>");
    }

    @Test
    void whenTwoPeopleBlockEachOtherTheyOnlySeeEachOtherAgainOnceBothUnblock() throws Exception {
        block("alice", "bob", "feed");
        block("bob", "alice", "feed");

        assertThat(page("/discover/blocked", "alice")).doesNotContain("<dd>bob</dd>");
        assertThat(page("/discover/blocked", "bob")).doesNotContain("<dd>alice</dd>");

        unblock("alice", "bob");
        assertThat(page("/discover/blocked", "bob")).contains("<dd>alice</dd>"); // bob can unblock alice now
        assertThat(page("/discover", "alice")).doesNotContain("<dd>bob</dd>"); // alice is still blocked by bob
        unblock("bob", "alice");
        assertThat(page("/discover", "alice")).contains("<dd>bob</dd>");
        assertThat(page("/discover", "bob")).contains("<dd>alice</dd>");
    }

    // ---------- Unblocking resets following ----------

    @Test
    void unblockingResetsFollowingInBothDirections() throws Exception {
        follows.follow("alice", "bob");
        follows.follow("bob", "alice");
        follows.follow("alice", "carol");
        block("alice", "bob", "feed");
        assertThat(follows.followedBy("alice")).containsExactlyInAnyOrder("bob", "carol"); // Hidden, not removed yet

        unblock("alice", "bob");

        assertThat(follows.followedBy("alice")).containsExactly("carol"); // Other follows are kept
        assertThat(follows.followedBy("bob")).isEmpty();
        for (String path : new String[] { "/discover/following", "/discover/followers" }) {
            assertThat(page(path, "alice")).doesNotContain("<dd>bob</dd>");
            assertThat(page(path, "bob")).doesNotContain("<dd>alice</dd>");
        }
        // Back to nothing: both Follow buttons are there again
        assertThat(page("/discover", "alice")).contains("action=\"/discover/follow\"")
                .doesNotContain("aria-label=\"Unfollow bob\"");
        assertThat(page("/discover", "bob")).doesNotContain("aria-label=\"Unfollow alice\"");
    }

    @Test
    void theFollowingOfBothUsersIsResetEvenWhenOnlyTheBlockedOneFollowed() throws Exception {
        follows.follow("bob", "alice");
        block("alice", "bob", "feed");
        unblock("alice", "bob");

        assertThat(follows.followedBy("bob")).isEmpty();
        assertThat(page("/discover/followers", "alice")).doesNotContain("<dd>bob</dd>");
    }

    @Test
    void unblockingSomeoneWhoIsNotBlockedResetsNothing() throws Exception {
        follows.follow("alice", "bob");
        follows.follow("bob", "alice");

        unblock("alice", "bob"); // Never blocked, e.g. from an old page or a made-up request
        unblock("alice", "nobody");

        assertThat(follows.followedBy("alice")).containsExactly("bob");
        assertThat(follows.followedBy("bob")).containsExactly("alice");
    }

    @Test
    void unblockingTwiceOnlyResetsFollowingOnce() throws Exception {
        block("alice", "bob", "feed");
        unblock("alice", "bob");
        follows.follow("alice", "bob");
        follows.follow("bob", "alice");

        unblock("alice", "bob"); // A repeat of the Unblock click: the block is already gone

        assertThat(follows.followedBy("alice")).containsExactly("bob");
        assertThat(follows.followedBy("bob")).containsExactly("alice");
    }

    @Test
    void unblockingOneBlockDoesNotResetFollowingWithSomeoneElse() throws Exception {
        follows.follow("alice", "carol");
        follows.follow("carol", "alice");
        block("alice", "bob", "feed");
        unblock("alice", "bob");

        assertThat(follows.followedBy("alice")).containsExactly("carol");
        assertThat(follows.followedBy("carol")).containsExactly("alice");
    }

    @Test
    void theOtherUsersBlockIsNotUndoneByUnblockingThem() throws Exception {
        follows.follow("alice", "bob");
        block("bob", "alice", "feed");
        block("alice", "bob", "feed");
        unblock("alice", "bob");

        assertThat(blocks.blockedBy("bob")).containsExactly("alice");
        assertThat(follows.followedBy("alice")).isEmpty(); // Reset
        follows.follow("alice", "bob"); // bob's block still stops alice from following
        assertThat(follows.followedBy("alice")).isEmpty();
    }

    // ---------- The Blocked tab ----------

    @Test
    void everyCardOnTheBlockedTabHasAYellowUnblockButtonAndNoBlockOrFollowButton() throws Exception {
        block("alice", "carol", "feed");
        block("alice", "bob", "feed");

        String html = page("/discover/blocked", "alice");
        assertThat(html).containsSubsequence(
                "<dd>bob</dd>", UNBLOCK, "name=\"username\" value=\"bob\"",
                "class=\"button button-warning\"", "aria-label=\"Unblock bob\"", ">Unblock</button>",
                "<dd>carol</dd>", UNBLOCK, "name=\"username\" value=\"carol\"", ">Unblock</button>");
        assertThat(html).doesNotContain("action=\"/discover/block\"").doesNotContain("action=\"/discover/follow\"")
                .doesNotContain("action=\"/discover/unfollow\"");
    }

    @Test
    void unblockingPutsThePersonBackAndComesBackToTheBlockedTab() throws Exception {
        block("alice", "bob", "feed");
        block("alice", "carol", "feed");
        unblock("alice", "bob").andExpect(redirectedUrl("/discover/blocked"));

        assertThat(blocks.blockedBy("alice")).containsExactly("carol");
        assertThat(page("/discover", "alice")).contains("<dd>bob</dd>").doesNotContain("<dd>carol</dd>");
        assertThat(page("/discover/blocked", "alice")).doesNotContain("<dd>bob</dd>").contains("<dd>carol</dd>");
        // Unblocking someone who isn't blocked leaves things as they are
        unblock("alice", "bob").andExpect(redirectedUrl("/discover/blocked"));
        unblock("alice", "nobody");
        assertThat(blocks.blockedBy("alice")).containsExactly("carol");
    }

    @Test
    void unblockingOnlyRemovesTheUsersOwnBlock() throws Exception {
        block("alice", "carol", "feed");
        block("bob", "carol", "feed");
        unblock("alice", "carol");

        assertThat(blocks.blockedBy("alice")).isEmpty();
        assertThat(blocks.blockedBy("bob")).containsExactly("carol");
    }

    @Test
    void theBlockedTabSaysWhenNobodyIsBlocked() throws Exception {
        mockMvc.perform(get("/discover/blocked").with(user("alice")))
                .andExpect(content().string(containsString("You haven&#39;t blocked anyone.")))
                .andExpect(content().string(not(containsString(UNBLOCK))));
    }

    @Test
    void privateDetailsAreLeftOutOnTheBlockedTabToo() throws Exception {
        var bob = repository.findByUsername("bob").orElseThrow();
        bob.setTagsPrivate(true);
        bob.setProfile(new ProfileForm("Bobby", "Builder", null, null, null, null, null, null,
                false, true, false, false, false, true));
        repository.saveAndFlush(bob);
        block("alice", "bob", "feed");

        mockMvc.perform(get("/discover/blocked").with(user("alice")))
                .andExpect(content().string(containsString("<dd>Bobby</dd>")))
                .andExpect(content().string(not(containsString("Builder"))))
                .andExpect(content().string(not(containsString("<dt>Tags</dt>"))));
    }

    @Test
    void blockingAndUnblockingNeedALoginAndACsrfToken() throws Exception {
        for (String path : new String[] { "/discover/block", "/discover/unblock" }) {
            mockMvc.perform(post(path).with(csrf()).param("username", "bob"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post(path).with(user("alice")).param("username", "bob"))
                    .andExpect(status().isForbidden());
        }

        assertThat(blocks.blockedBy("alice")).isEmpty();
    }
}
