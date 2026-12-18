package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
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

import jakarta.persistence.EntityManager;

import org.hamcrest.Matcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Tags on My Account: adding, changing and deleting them. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Accounts created by a test are removed afterwards
class TagTests {

    // The tag privacy checkbox, ticked
    private static final Matcher<String> CHECKED_TAGS_PRIVATE =
            matchesPattern("(?s).*name=\"tagsPrivate\"[^>]* checked=\"checked\".*");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void createUsers() {
        repository.saveAndFlush(new UserAccount("alice", "{noop}unused", Role.USER));
        repository.saveAndFlush(new UserAccount("bob", "{noop}unused", Role.USER));
    }

    private ResultActions add(String username, String tag) throws Exception {
        return mockMvc.perform(post("/account/tags").with(user(username)).with(csrf()).param("tag", tag));
    }

    private ResultActions edit(String username, String oldTag, String tag) throws Exception {
        return mockMvc.perform(post("/account/tags/edit").with(user(username)).with(csrf())
                .param("oldTag", oldTag).param("tag", tag));
    }

    private ResultActions delete(String username, String oldTag) throws Exception {
        return mockMvc.perform(post("/account/tags/delete").with(user(username)).with(csrf())
                .param("oldTag", oldTag));
    }

    // Read from the database again, not from objects Hibernate still has in memory
    private List<String> savedTags(String username) {
        entityManager.flush();
        entityManager.clear();
        return List.copyOf(repository.findByUsername(username).orElseThrow().getTags());
    }

    @Test
    void tagsCanHaveSpacesAndAreShownInTheOrderAdded() throws Exception {
        add("alice", " Spring   Boot ").andExpect(redirectedUrl("/account?tagAdded#tags"));
        add("alice", "Java");

        assertThat(savedTags("alice")).containsExactly("Spring Boot", "Java");
        assertThat(savedTags("bob")).isEmpty();
        mockMvc.perform(get("/account?tagAdded").with(user("alice")))
                .andExpect(content().string(containsString("Your tag is added.")))
                .andExpect(content().string(stringContainsInOrder("value=\"Spring Boot\"", "value=\"Java\"")));
    }

    @Test
    void aNewAccountHasNoTags() throws Exception {
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(containsString("<h2>Tags</h2>")))
                .andExpect(content().string(containsString("No tags yet.")))
                .andExpect(content().string(containsString("action=\"/account/tags\"")));
    }

    @Test
    void aTagCanBeChangedAndKeepsItsPlace() throws Exception {
        add("alice", "Java");
        add("alice", "Hiking");
        edit("alice", "Java", "Kotlin").andExpect(redirectedUrl("/account?tagSaved#tags"));

        assertThat(savedTags("alice")).containsExactly("Kotlin", "Hiking");
    }

    @Test
    void onlyTheCaseOfATagCanBeChanged() throws Exception {
        add("alice", "spring boot");
        edit("alice", "spring boot", "Spring Boot").andExpect(redirectedUrl("/account?tagSaved#tags"));

        assertThat(savedTags("alice")).containsExactly("Spring Boot");
    }

    @Test
    void aTagCanBeDeleted() throws Exception {
        add("alice", "Java");
        add("alice", "Hiking");
        delete("alice", "Java").andExpect(redirectedUrl("/account?tagDeleted#tags"));

        assertThat(savedTags("alice")).containsExactly("Hiking");
    }

    @Test
    void theSameTagCannotBeAddedTwiceWhateverItsCase() throws Exception {
        add("alice", "Spring Boot");
        add("alice", "spring  BOOT")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You already have that tag.")));
        add("alice", "Java");
        edit("alice", "Java", "SPRING BOOT")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You already have that tag.")));

        assertThat(savedTags("alice")).containsExactly("Spring Boot", "Java");
        add("bob", "Spring Boot").andExpect(redirectedUrl("/account?tagAdded#tags")); // Each user's own
    }

    @ParameterizedTest
    @ValueSource(strings = { "C++", "C#", ".NET", "Node.js", "R&D", "O'Reilly", "Front-end", "Élan", "Пароль 2" })
    void tagsCanHaveAFewCharactersBesidesLettersAndNumbers(String tag) throws Exception {
        add("alice", tag).andExpect(redirectedUrl("/account?tagAdded#tags"));

        assertThat(savedTags("alice")).containsExactly(tag);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "''                                  | Enter a tag.",
            "'   '                               | Enter a tag.",
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa     | Use at most 30 characters.",
            "<b>bold</b>                         | Use letters, numbers, spaces and",
            "---                                 | with at least one letter or number",
            "a,b                                 | Use letters, numbers, spaces and"
    })
    void invalidTagsAreRefusedWithTheReason(String tag, String reason) throws Exception {
        add("alice", tag)
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(reason)));

        assertThat(savedTags("alice")).isEmpty();
    }

    @Test
    void aMistakeWhenChangingATagIsShownOnThatTagWithWhatWasTyped() throws Exception {
        add("alice", "Java");
        add("alice", "Hiking");

        edit("alice", "Hiking", "Hiking!")
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder(
                        "value=\"Java\"", "value=\"Hiking!\"", "aria-invalid=\"true\"", "Use letters, numbers")));
        assertThat(savedTags("alice")).containsExactly("Java", "Hiking");
    }

    @Test
    void noMoreThanTwentyTags() throws Exception {
        for (int i = 1; i <= 20; i++) {
            add("alice", "Tag " + i).andExpect(redirectedUrl("/account?tagAdded#tags"));
        }
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(containsString("You have the most tags you can.")))
                .andExpect(content().string(not(containsString("action=\"/account/tags\""))));

        // From a page shown before the 20th was added, e.g. in another tab
        add("alice", "One too many").andExpect(redirectedUrl("/account#tags"));
        assertThat(savedTags("alice")).hasSize(20).doesNotContain("One too many");
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(not(containsString("action=\"/account/tags\""))));
    }

    @Test
    void changingOrDeletingATagThatIsGoneJustShowsTheTagsAgain() throws Exception {
        add("alice", "Java");

        edit("alice", "Hiking", "Running").andExpect(redirectedUrl("/account#tags"));
        delete("alice", "Hiking").andExpect(redirectedUrl("/account?tagDeleted#tags"));
        // bob can't touch alice's tags: each request only ever changes the logged-in user's own
        delete("bob", "Java");

        assertThat(savedTags("alice")).containsExactly("Java");
    }

    @Test
    void publicTagsAreShownOnTheProfileCardInOrderToTheUserAndToOthers() throws Exception {
        add("alice", "Spring Boot");
        add("alice", "Java");

        for (String viewer : List.of("alice", "bob")) {
            mockMvc.perform(get("/discover").with(user(viewer)))
                    .andExpect(content().string(stringContainsInOrder(
                            "<dd>alice</dd>", "<dt>Tags</dt>", "<li>Spring Boot</li>", "<li>Java</li>")));
        }
    }

    @Test
    void privateTagsAreShownToNobodyOnTheProfileCards() throws Exception {
        add("alice", "Spring Boot");
        setPrivacy("alice", true);

        for (String viewer : List.of("alice", "bob")) {
            mockMvc.perform(get("/discover").with(user(viewer)))
                    .andExpect(content().string(not(containsString("Spring Boot"))))
                    .andExpect(content().string(not(containsString("<dt>Tags</dt>"))));
        }

        setPrivacy("alice", false);
        mockMvc.perform(get("/discover").with(user("bob")))
                .andExpect(content().string(containsString("<li>Spring Boot</li>")));
    }

    @Test
    void aUserWithoutTagsHasNoTagsRow() throws Exception {
        mockMvc.perform(get("/discover").with(user("alice")))
                .andExpect(content().string(not(containsString("<dt>Tags</dt>"))));
    }

    @Test
    void tagsAloneAreEnoughToBeListedForOthers() throws Exception {
        mockMvc.perform(get("/discover").with(user("bob")))
                .andExpect(content().string(not(containsString("<li class=\"profile-card\""))));

        add("alice", "Java");
        mockMvc.perform(get("/discover").with(user("bob")))
                .andExpect(content().string(containsString("<li class=\"profile-card\"")));
    }

    @Test
    void tagsAreEscapedOnTheProfileCard() throws Exception {
        // Tags can't have markup (see TagForm), but the page shouldn't rely on that alone
        UserAccount account = repository.findByUsername("alice").orElseThrow();
        account.addTag("<b>x</b>");
        repository.saveAndFlush(account);

        mockMvc.perform(get("/discover").with(user("bob")))
                .andExpect(content().string(containsString("<li>&lt;b&gt;x&lt;/b&gt;</li>")));
    }

    // Like a browser: the checkbox is only sent when it's ticked
    private ResultActions setPrivacy(String username, boolean ticked) throws Exception {
        var request = post("/account/tags/privacy").with(user(username)).with(csrf());
        return mockMvc.perform(ticked ? request.param("tagsPrivate", "true") : request);
    }

    private boolean tagsArePrivate(String username) {
        entityManager.flush();
        entityManager.clear();
        return repository.findByUsername(username).orElseThrow().isTagsPrivate();
    }

    @Test
    void tagsArePublicUntilTheUserChoosesOtherwise() throws Exception {
        assertThat(tagsArePrivate("alice")).isFalse();
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(containsString("name=\"tagsPrivate\"")))
                .andExpect(content().string(not(CHECKED_TAGS_PRIVATE)));
    }

    @Test
    void allTagsCanBeMadePrivateAndPublicAgain() throws Exception {
        add("alice", "Java");

        setPrivacy("alice", true).andExpect(redirectedUrl("/account?tagsPrivacySaved#tags"));
        assertThat(tagsArePrivate("alice")).isTrue();
        assertThat(savedTags("alice")).containsExactly("Java"); // The tags themselves are kept
        mockMvc.perform(get("/account?tagsPrivacySaved").with(user("alice")))
                .andExpect(content().string(containsString("Your tag privacy is saved.")))
                .andExpect(content().string(CHECKED_TAGS_PRIVATE));

        setPrivacy("alice", false);
        assertThat(tagsArePrivate("alice")).isFalse();
    }

    @Test
    void tagPrivacyIsEachUsersOwn() throws Exception {
        setPrivacy("alice", true);

        assertThat(tagsArePrivate("alice")).isTrue();
        assertThat(tagsArePrivate("bob")).isFalse();
    }

    @Test
    void changingTagPrivacyNeedsALoginAndACsrfToken() throws Exception {
        mockMvc.perform(post("/account/tags/privacy").with(csrf()).param("tagsPrivate", "true"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/account/tags/privacy").with(user("alice")).param("tagsPrivate", "true"))
                .andExpect(status().isForbidden());

        assertThat(tagsArePrivate("alice")).isFalse();
    }

    @Test
    void changingTagsNeedsALoginAndACsrfToken() throws Exception {
        mockMvc.perform(post("/account/tags").with(csrf()).param("tag", "Java"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/account/tags").with(user("alice")).param("tag", "Java"))
                .andExpect(status().isForbidden());

        assertThat(savedTags("alice")).isEmpty();
    }
}
