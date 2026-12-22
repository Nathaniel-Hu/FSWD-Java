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
        // Everyone has a tag of their own, so they're listed in the feed. None has a letter pair
        // that the username searches below look for, so those only find usernames.
        String[][] people = { { "alice", "Spring" }, { "alan", "Kotlin" }, { "bob", "Rust" }, { "malcolm", "Swift" } };
        for (String[] person : people) {
            var account = new UserAccount(person[0], "{noop}unused", Role.USER);
            account.addTag(person[1]);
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

    // ---------- Searching by tag ----------

    @Test
    void theSearchFindsTagsToo() throws Exception {
        String page = page("/discover", "RUS");

        assertThat(lists(page, "bob")).isTrue();
        assertThat(lists(page, "alan")).isFalse();
        assertThat(lists(page("/discover", "kot"), "alan")).isTrue();
    }

    @Test
    void someoneMatchingByUsernameAndTagIsListedOnce() throws Exception {
        var account = repository.findByUsername("bob").orElseThrow();
        account.addTag("Bobsled");
        repository.saveAndFlush(account);

        String page = page("/discover", "bob");
        assertThat(page.split("<dd>bob</dd>", -1)).hasSize(2); // Once: split gives one more part than matches
    }

    @Test
    void aUsernameAndSomeoneElsesTagBothCountInTheSameSearch() throws Exception {
        // "al" is in alan's username; carol's tag "Algorithms" has it too
        var carol = new UserAccount("carol", "{noop}unused", Role.USER);
        carol.addTag("Algorithms");
        repository.saveAndFlush(carol);

        String page = page("/discover", "al");
        assertThat(lists(page, "alan")).isTrue();
        assertThat(lists(page, "malcolm")).isTrue();
        assertThat(lists(page, "carol")).isTrue();
        assertThat(lists(page, "bob")).isFalse();
    }

    @Test
    void everyTabSearchesTheTagsOfItsOwnPeopleOnly() throws Exception {
        follows.follow("bob", "alice");
        follows.follow("alice", "malcolm");
        blocks.block("alice", "alan");

        assertThat(lists(page("/discover/followers", "rust"), "bob")).isTrue();
        assertThat(lists(page("/discover/followers", "swift"), "malcolm")).isFalse();
        assertThat(lists(page("/discover/following", "swift"), "malcolm")).isTrue();
        assertThat(lists(page("/discover/following", "rust"), "bob")).isFalse();
        assertThat(lists(page("/discover/blocked", "kotlin"), "alan")).isTrue();
        assertThat(lists(page("/discover/blocked", "rust"), "bob")).isFalse();
        assertThat(lists(page("/discover", "kotlin"), "alan")).isFalse(); // Blocked people aren't in the feed
    }

    @Test
    void privateTagsAreNeverFoundEvenWhenTagSearchIsOn() throws Exception {
        var bob = repository.findByUsername("bob").orElseThrow();
        bob.setTagsPrivate(true);
        repository.saveAndFlush(bob);

        assertThat(bob.isTagsSearchable()).isTrue();
        assertThat(page("/discover", "rust")).doesNotContain("bob");
        assertThat(page("/discover", "rust")).contains("Nobody in the Feed matches your search.");
        // Making them public again makes them findable
        bob.setTagsPrivate(false);
        repository.saveAndFlush(bob);
        assertThat(lists(page("/discover", "rust"), "bob")).isTrue();
    }

    // ---------- Turning off being found by username or by tag ----------

    // Like a browser: the checkboxes are only sent when they're ticked
    private ResultActions setSearchable(String username, boolean byUsername, boolean byTags) throws Exception {
        var request = post("/account/search").with(user(username)).with(csrf());
        if (!byUsername) {
            request = request.param("hideUsernameFromSearch", "true");
        }
        if (!byTags) {
            request = request.param("hideTagsFromSearch", "true");
        }
        return mockMvc.perform(request);
    }

    private UserAccount saved(String username) {
        entityManager.flush();
        entityManager.clear();
        return repository.findByUsername(username).orElseThrow();
    }

    private static String checkedPattern(String checkbox) {
        return "(?s).*name=\"" + checkbox + "\"[^>]* checked=\"checked\".*";
    }

    @Test
    void peopleCanBeFoundByUsernameAndTagsUntilTheyTurnThemOff() throws Exception {
        assertThat(saved("bob").isUsernameSearchable()).isTrue();
        assertThat(saved("bob").isTagsSearchable()).isTrue();
        mockMvc.perform(get("/account").with(user("bob")))
                .andExpect(content().string(containsString("name=\"hideUsernameFromSearch\"")))
                .andExpect(content().string(containsString("name=\"hideTagsFromSearch\"")))
                .andExpect(content().string(not(matchesPattern(checkedPattern("hideUsernameFromSearch")))))
                .andExpect(content().string(not(matchesPattern(checkedPattern("hideTagsFromSearch")))));
    }

    @Test
    void eachSettingCanBeTurnedOffAndOnAgainOnItsOwn() throws Exception {
        setSearchable("bob", false, true).andExpect(redirectedUrl("/account?searchSaved#search"));
        assertThat(saved("bob").isUsernameSearchable()).isFalse();
        assertThat(saved("bob").isTagsSearchable()).isTrue();
        mockMvc.perform(get("/account?searchSaved").with(user("bob")))
                .andExpect(content().string(containsString("Your search setting is saved.")))
                .andExpect(content().string(matchesPattern(checkedPattern("hideUsernameFromSearch"))))
                .andExpect(content().string(not(matchesPattern(checkedPattern("hideTagsFromSearch")))));

        setSearchable("bob", true, false);
        assertThat(saved("bob").isUsernameSearchable()).isTrue();
        assertThat(saved("bob").isTagsSearchable()).isFalse();
        mockMvc.perform(get("/account").with(user("bob")))
                .andExpect(content().string(not(matchesPattern(checkedPattern("hideUsernameFromSearch")))))
                .andExpect(content().string(matchesPattern(checkedPattern("hideTagsFromSearch"))));

        setSearchable("bob", true, true);
        assertThat(saved("bob").isUsernameSearchable()).isTrue();
        assertThat(saved("bob").isTagsSearchable()).isTrue();
    }

    @Test
    void turningOffUsernameSearchStillAllowsFindingByTag() throws Exception {
        setSearchable("bob", false, true);

        assertThat(lists(page("/discover", "bob"), "bob")).isFalse();
        assertThat(lists(page("/discover", "rust"), "bob")).isTrue();
    }

    @Test
    void turningOffTagSearchStillAllowsFindingByUsername() throws Exception {
        setSearchable("bob", true, false);

        assertThat(lists(page("/discover", "rust"), "bob")).isFalse();
        assertThat(lists(page("/discover", "bob"), "bob")).isTrue();
    }

    @Test
    void someoneWhoTurnedBothOffIsNotFoundOnAnyTab() throws Exception {
        follows.follow("bob", "alice");
        follows.follow("alice", "bob");
        blocks.block("alice", "malcolm");
        setSearchable("bob", false, false);
        setSearchable("malcolm", false, false);

        for (String query : new String[] { "bob", "rust", "malcolm", "swift" }) {
            for (String path : new String[] { "/discover", "/discover/followers", "/discover/following",
                    "/discover/blocked" }) {
                assertThat(page(path, query)).doesNotContain("<dd>bob</dd>").doesNotContain("<dd>malcolm</dd>");
            }
        }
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
    void changingTheSettingsNeedsALoginAndACsrfToken() throws Exception {
        mockMvc.perform(post("/account/search").with(csrf()).param("hideUsernameFromSearch", "true"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/account/search").with(user("bob")).param("hideTagsFromSearch", "true"))
                .andExpect(status().isForbidden());

        assertThat(saved("bob").isUsernameSearchable()).isTrue();
        assertThat(saved("bob").isTagsSearchable()).isTrue();
    }

    @Test
    void searchSettingsAreEachUsersOwn() throws Exception {
        setSearchable("bob", false, false);

        assertThat(saved("alan").isUsernameSearchable()).isTrue();
        assertThat(saved("alan").isTagsSearchable()).isTrue();
    }
}
