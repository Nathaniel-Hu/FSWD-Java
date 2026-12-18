package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** The Block button on the profile cards of the Discover tabs. It's only there for now: it does nothing. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Accounts and follows created by a test are removed afterwards
class BlockButtonTests {

    private static final Pattern BLOCK_BUTTON = Pattern.compile(
            "<button class=\"button button-danger\" type=\"button\" aria-label=\"Block (\\S+)\">Block</button>");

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
        follows.follow("alice", "bob");
        follows.follow("carol", "alice");
        follows.follow("bob", "alice");
    }

    private List<String> blockedOn(String path) throws Exception {
        return blockedOn(path, "alice");
    }

    // The usernames on the Block buttons of a tab, in page order
    private List<String> blockedOn(String path, String viewer) throws Exception {
        String html = mockMvc.perform(get(path).with(user(viewer))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return BLOCK_BUTTON.matcher(html).results().map(match -> match.group(1)).toList();
    }

    @Test
    void everyOtherCardInTheFeedHasABlockButton() throws Exception {
        assertThat(blockedOn("/discover")).containsExactly("bob", "carol");
    }

    @Test
    void everyCardOnTheFollowingTabHasABlockButton() throws Exception {
        follows.follow("alice", "carol");

        assertThat(blockedOn("/discover/following")).containsExactly("bob", "carol");
    }

    @Test
    void everyCardOnTheFollowersTabHasABlockButton() throws Exception {
        assertThat(blockedOn("/discover/followers")).containsExactly("bob", "carol");
    }

    @Test
    void theUsersOwnCardHasNoBlockButton() throws Exception {
        // alice's own "My Profile" card is on the feed, but only bob and carol can be blocked
        assertThat(blockedOn("/discover", "alice")).doesNotContain("alice");
    }

    @Test
    void tabsWithoutCardsHaveNoBlockButton() throws Exception {
        repository.saveAndFlush(new UserAccount("erin", "{noop}unused", Role.USER)); // No follows either way

        assertThat(blockedOn("/discover/following", "erin")).isEmpty();
        assertThat(blockedOn("/discover/followers", "erin")).isEmpty();
    }

    @Test
    void theBlockButtonIsNotAFormSoPressingItSendsNothing() throws Exception {
        String html = mockMvc.perform(get("/discover").with(user("alice"))).andReturn().getResponse()
                .getContentAsString();

        // The Blocked tab link (/discover/blocked) is fine; a form that blocks someone is not
        assertThat(html).doesNotContainPattern("action=\"[^\"]*block");
        // Nothing on the server to receive it either
        mockMvc.perform(post("/discover/block").with(user("alice")).with(csrf()).param("username", "bob"))
                .andExpect(status().is4xxClientError());
    }
}
