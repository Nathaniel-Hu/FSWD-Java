package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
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

    @Autowired
    private EntityManager entityManager;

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

    // ---------- Turning off being found by username ----------

    // Like a browser: the checkbox is only sent when it's ticked
    private ResultActions setSearchable(String username, boolean searchable) throws Exception {
        var request = post("/account/search").with(user(username)).with(csrf());
        return mockMvc.perform(searchable ? request : request.param("hideFromSearch", "true"));
    }

    private boolean isSearchable(String username) {
        entityManager.flush();
        entityManager.clear();
        return repository.findByUsername(username).orElseThrow().isSearchable();
    }

    @Test
    void peopleCanBeFoundUntilTheyTurnItOff() throws Exception {
        assertThat(isSearchable("bob")).isTrue();
        mockMvc.perform(get("/account").with(user("bob")))
                .andExpect(content().string(containsString("name=\"hideFromSearch\"")))
                .andExpect(content().string(not(matchesPattern(
                        "(?s).*name=\"hideFromSearch\"[^>]* checked=\"checked\".*"))));
    }

    @Test
    void theSettingCanBeTurnedOffAndOnAgain() throws Exception {
        setSearchable("bob", false).andExpect(redirectedUrl("/account?searchSaved#search"));
        assertThat(isSearchable("bob")).isFalse();
        mockMvc.perform(get("/account?searchSaved").with(user("bob")))
                .andExpect(content().string(containsString("Your search setting is saved.")))
                .andExpect(content().string(matchesPattern(
                        "(?s).*name=\"hideFromSearch\"[^>]* checked=\"checked\".*")));

        setSearchable("bob", true);
        assertThat(isSearchable("bob")).isTrue();
    }

    @Test
    void someoneWhoTurnedItOffIsNotFoundOnAnyTab() throws Exception {
        follows.follow("bob", "alice");
        follows.follow("alice", "bob");
        blocks.block("alice", "malcolm");
        setSearchable("bob", false);
        setSearchable("malcolm", false);

        assertThat(lists(page("/discover", "bob"), "bob")).isFalse();
        assertThat(lists(page("/discover/followers", "bob"), "bob")).isFalse();
        assertThat(lists(page("/discover/following", "bob"), "bob")).isFalse();
        assertThat(lists(page("/discover/blocked", "malcolm"), "malcolm")).isFalse();
        // Still listed when nobody searches, and others are unaffected
        assertThat(lists(page("/discover", null), "bob")).isTrue();
        assertThat(lists(page("/discover/blocked", null), "malcolm")).isTrue();
        assertThat(lists(page("/discover", "al"), "alan")).isTrue();
        // They can't be found, but they can still search for others
        var found = mockMvc.perform(get("/discover").with(user("bob")).param("q", "alan"))
                .andReturn().getResponse().getContentAsString();
        assertThat(lists(found, "alan")).isTrue();
    }

    @Test
    void changingTheSettingNeedsALoginAndACsrfToken() throws Exception {
        mockMvc.perform(post("/account/search").with(csrf()).param("hideFromSearch", "true"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/account/search").with(user("bob"))).andExpect(status().isForbidden());

        assertThat(isSearchable("bob")).isTrue();
    }
}
