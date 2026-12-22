package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** The search box on each Discover tab, which only searches the people on that tab. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Accounts, follows and blocks created by a test are removed afterwards
class SearchTests {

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
        for (String name : new String[] { "alice", "alan", "bob", "malcolm" }) {
            var account = new UserAccount(name, "{noop}unused", Role.USER);
            account.addTag("Java");
            repository.saveAndFlush(account);
        }
    }

    private String page(String path, String query) throws Exception {
        var request = get(path).with(user("alice"));
        return mockMvc.perform(query == null ? request : request.param("q", query))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static boolean lists(String page, String username) {
        return page.contains("<dd>" + username + "</dd>");
    }

    @Test
    void everyTabHasASearchBoxThatSearchesItself() throws Exception {
        String[] paths = { "/discover", "/discover/followers", "/discover/following", "/discover/blocked" };
        for (String path : paths) {
            String page = page(path, null);
            assertThat(page).contains("action=\"" + path + "\"").contains("type=\"search\"").contains("name=\"q\"");
        }
    }

    @Test
    void theFeedKeepsOnlyUsernamesContainingTheTextIgnoringCase() throws Exception {
        String page = page("/discover", " AL ");

        assertThat(lists(page, "alan")).isTrue();
        assertThat(lists(page, "malcolm")).isTrue();
        assertThat(lists(page, "bob")).isFalse();
        // My Profile stays, and the box shows the text again
        assertThat(lists(page, "alice")).isTrue();
        assertThat(page).contains("value=\"AL\"");
        assertThat(lists(page("/discover", "   "), "bob")).isTrue();
    }

    @Test
    void aSearchWithNoMatchesSaysSo() throws Exception {
        assertThat(page("/discover", "zzz")).contains("Nobody in the Feed matches your search.");
    }

    @Test
    void followersAndFollowingOnlySearchTheirOwnPeople() throws Exception {
        follows.follow("bob", "alice");
        follows.follow("alan", "alice");
        follows.follow("alice", "malcolm");
        follows.follow("alice", "bob");

        String followers = page("/discover/followers", "a");
        assertThat(lists(followers, "alan")).isTrue();
        assertThat(lists(followers, "bob")).isFalse();
        // malcolm matches, but alice follows malcolm; he doesn't follow her
        assertThat(lists(page("/discover/followers", "malcolm"), "malcolm")).isFalse();

        String following = page("/discover/following", "m");
        assertThat(lists(following, "malcolm")).isTrue();
        assertThat(lists(following, "bob")).isFalse();
        assertThat(lists(page("/discover/following", "alan"), "alan")).isFalse();
        assertThat(page("/discover/following", "alan")).contains("None of the people you follow match your search.");
    }

    @Test
    void theBlockedTabOnlySearchesTheBlockedPeople() throws Exception {
        blocks.block("alice", "bob");
        blocks.block("alice", "malcolm");

        String page = page("/discover/blocked", "BO");
        assertThat(lists(page, "bob")).isTrue();
        assertThat(lists(page, "malcolm")).isFalse();
        assertThat(lists(page("/discover/blocked", "alan"), "alan")).isFalse();
        // Searching the feed doesn't find people who are blocked
        assertThat(lists(page("/discover", "bob"), "bob")).isFalse();
    }
}
