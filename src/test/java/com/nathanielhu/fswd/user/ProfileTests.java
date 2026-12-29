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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** The optional profile (name, location and links): editing it on My Account, and showing it on Discover. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Accounts created by a test are removed afterwards
class ProfileTests {

    // A new account: only the email is private
    private static final ProfileForm NEW = new ProfileForm(null, null, null, null, null, null, null, null,
            false, false, false, false, false, true);

    // After saving the form with nothing filled in or ticked
    private static final ProfileForm EMPTY = new ProfileForm(null, null, null, null, null, null, null, null,
            false, false, false, false, false, false);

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

    private ResultActions save(String username, String firstName, String lastName, String location,
            String linkedinUrl, String githubUrl) throws Exception {
        return mockMvc.perform(post("/account/profile").with(user(username)).with(csrf())
                .param("firstName", firstName).param("lastName", lastName).param("location", location)
                .param("linkedinUrl", linkedinUrl).param("githubUrl", githubUrl));
    }

    // Read from the database again, not from objects Hibernate still has in memory
    private ProfileForm savedProfile(String username) {
        entityManager.flush();
        entityManager.clear();
        return ProfileForm.of(repository.findByUsername(username).orElseThrow());
    }

    @Test
    void theProfileIsSavedAndShownAgain() throws Exception {
        save("alice", " Alice ", "O'Neil", "Toronto, Canada",
                "https://www.linkedin.com/in/alice", "https://github.com/alice")
                .andExpect(redirectedUrl("/account?profileSaved"));

        assertThat(savedProfile("alice")).isEqualTo(new ProfileForm("Alice", "O'Neil", "Toronto, Canada",
                null, null, null,
                "https://www.linkedin.com/in/alice", "https://github.com/alice",
                false, false, false, false, false, false));
        assertThat(savedProfile("bob")).isEqualTo(NEW);
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(containsString("value=\"Alice\"")))
                .andExpect(content().string(containsString("value=\"Toronto, Canada\"")))
                .andExpect(content().string(containsString("value=\"https://github.com/alice\"")));
    }

    @Test
    void everyFieldIsOptionalAndCanBeCleared() throws Exception {
        save("alice", "Alice", "Smith", "Toronto", "linkedin.com/in/alice", "github.com/alice");
        save("alice", "", " ", "", "", "").andExpect(redirectedUrl("/account?profileSaved"));

        assertThat(savedProfile("alice")).isEqualTo(EMPTY);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "firstNamePrivate", "lastNamePrivate", "locationPrivate", "linkedinPrivate", "githubPrivate", "emailPrivate"
    })
    void eachFieldCanBeMadePrivateAndBackOnItsOwn(String checkbox) throws Exception {
        mockMvc.perform(post("/account/profile").with(user("alice")).with(csrf()).param(checkbox, "true"))
                .andExpect(redirectedUrl("/account?profileSaved"));

        // Only the ticked one is private
        assertThat(savedProfile("alice")).isEqualTo(new ProfileForm(null, null, null, null, null, null, null, null,
                checkbox.equals("firstNamePrivate"), checkbox.equals("lastNamePrivate"),
                checkbox.equals("locationPrivate"), checkbox.equals("linkedinPrivate"),
                checkbox.equals("githubPrivate"), checkbox.equals("emailPrivate")));
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(matchesPattern(
                        "(?s).*name=\"" + checkbox + "\"[^>]* checked=\"checked\".*")));

        // Browsers leave out checkboxes that aren't ticked
        mockMvc.perform(post("/account/profile").with(user("alice")).with(csrf()))
                .andExpect(redirectedUrl("/account?profileSaved"));
        assertThat(savedProfile("alice")).isEqualTo(EMPTY);
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(not(containsString("checked=\"checked\""))));
    }

    @Test
    void aMistakeInAFieldKeepsTheTickedCheckboxes() throws Exception {
        mockMvc.perform(post("/account/profile").with(user("alice")).with(csrf())
                .param("githubUrl", "alice").param("githubPrivate", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("checked=\"checked\"")));
    }

    @Test
    void theAdminHasAProfileToo() throws Exception {
        save("test-admin", "Ada", "", "", "", "").andExpect(redirectedUrl("/account?profileSaved"));

        assertThat(savedProfile("test-admin").firstName()).isEqualTo("Ada");
    }

    @ParameterizedTest
    @CsvSource({
            "linkedin.com/in/alice,            github.com/alice",
            "http://ca.linkedin.com/in/alice/, http://www.github.com/alice/",
            "https://linkedin.com/in/alice?trk=x, HTTPS://GitHub.com/Alice-1"
    })
    void linksCanBeTypedInDifferentWays(String linkedinUrl, String githubUrl) throws Exception {
        save("alice", "", "", "", linkedinUrl, githubUrl).andExpect(redirectedUrl("/account?profileSaved"));

        assertThat(savedProfile("alice").linkedinUrl()).startsWith("https://");
        assertThat(savedProfile("alice").githubUrl()).startsWithIgnoringCase("https://");
    }

    @ParameterizedTest
    @CsvSource({
            "linkedinUrl, javascript:alert(1)//linkedin.com/in/alice",
            "linkedinUrl, https://evil.example/linkedin.com/in/alice",
            "linkedinUrl, https://linkedin.com.evil.example/in/alice",
            "linkedinUrl, https://github.com/alice",
            "githubUrl,   javascript:alert(1)",
            "githubUrl,   https://github.com@evil.example/alice",
            "githubUrl,   https://evilgithub.com/alice",
            "githubUrl,   alice"
    })
    void otherLinksAreRefusedAndWhatWasTypedIsKept(String field, String link) throws Exception {
        mockMvc.perform(post("/account/profile").with(user("alice")).with(csrf())
                .param("firstName", "Alice").param(field, link))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("profileForm", field))
                .andExpect(content().string(containsString("value=\"Alice\"")))
                .andExpect(content().string(containsString("value=\"" + link + "\"")))
                .andExpect(content().string(containsString("Enter a link to a ")));

        assertThat(savedProfile("alice")).isEqualTo(NEW);
    }

    @Test
    void valuesThatAreTooLongAreRefused() throws Exception {
        save("alice", "a".repeat(51), "a".repeat(51), "a".repeat(101),
                "linkedin.com/in/" + "a".repeat(200), "github.com/" + "a".repeat(200))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("profileForm",
                        "firstName", "lastName", "location", "linkedinUrl", "githubUrl"))
                .andExpect(content().string(containsString("Use at most 50 characters.")));
    }

    @Test
    void aMistakeInTheEmailFormStillShowsTheSavedProfile() throws Exception {
        save("alice", "Alice", "", "", "", "");

        mockMvc.perform(post("/account/email").with(user("alice")).with(csrf()).param("email", "not-an-email"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"Alice\"")));
    }

    // ---------- The Discover page ----------

    private ResultActions discoverAfterSaving(String... privateFields) throws Exception {
        var request = post("/account/profile").with(user("alice")).with(csrf())
                .param("firstName", "Firstname").param("lastName", "Lastname").param("location", "Toronto")
                .param("linkedinUrl", "linkedin.com/in/alice-in").param("githubUrl", "github.com/alice-hub");
        for (String field : privateFields) {
            request.param(field, "true");
        }
        mockMvc.perform(request).andExpect(redirectedUrl("/account?profileSaved"));
        return mockMvc.perform(get("/discover").with(user("alice"))).andExpect(status().isOk());
    }

    @Test
    void discoverShowsTheUsersOwnProfile() throws Exception {
        discoverAfterSaving()
                .andExpect(content().string(containsString("<h2>My Profile</h2>")))
                .andExpect(content().string(containsString("<dd>alice</dd>")))
                .andExpect(content().string(containsString("<dd>Firstname Lastname</dd>")))
                .andExpect(content().string(containsString("<dd>Toronto</dd>")))
                .andExpect(content().string(containsString("href=\"https://linkedin.com/in/alice-in\"")))
                .andExpect(content().string(containsString("href=\"https://github.com/alice-hub\"")))
                .andExpect(content().string(containsString("Nobody else is sharing their profile yet.")));
    }

    @ParameterizedTest
    @CsvSource({
            "firstNamePrivate, Firstname",
            "lastNamePrivate,  Lastname",
            "locationPrivate,  Toronto",
            "linkedinPrivate,  alice-in",
            "githubPrivate,    alice-hub"
    })
    void discoverLeavesOutOnlyThePrivateField(String checkbox, String hidden) throws Exception {
        var page = discoverAfterSaving(checkbox);
        for (String value : List.of("Firstname", "Lastname", "Toronto", "alice-in", "alice-hub")) {
            page.andExpect(content().string(value.equals(hidden)
                    ? not(containsString(value)) : containsString(value)));
        }
    }

    @Test
    void discoverShowsOnlyTheUsernameWhenEverythingIsPrivateOrEmpty() throws Exception {
        for (var page : List.of(
                mockMvc.perform(get("/discover").with(user("bob"))),
                discoverAfterSaving("firstNamePrivate", "lastNamePrivate", "locationPrivate",
                        "linkedinPrivate", "githubPrivate"))) {
            page.andExpect(content().string(containsString("<dt>Username</dt>")))
                    .andExpect(content().string(not(containsString("<dt>Name</dt>"))))
                    .andExpect(content().string(not(containsString("<dt>Location</dt>"))))
                    .andExpect(content().string(not(containsString("<dt>LinkedIn</dt>"))))
                    .andExpect(content().string(not(containsString("<dt>GitHub</dt>"))));
        }
    }

    @Test
    void discoverListsOtherPeopleByUsernameBelowTheUsersOwnProfile() throws Exception {
        repository.saveAndFlush(new UserAccount("zoe", "{noop}unused", Role.USER));
        save("zoe", "Zoe", "", "", "", "");
        save("alice", "Alice", "", "", "", "");
        save("bob", "", "", "Paris", "", "");

        String page = mockMvc.perform(get("/discover").with(user("bob")))
                .andExpect(content().string(stringContainsInOrder("My Profile", "<dd>bob</dd>", "<dd>Paris</dd>",
                        "Other People", "<dd>alice</dd>", "<dd>Alice</dd>", "<dd>zoe</dd>", "<dd>Zoe</dd>")))
                .andExpect(content().string(not(containsString("Nobody else"))))
                .andReturn().getResponse().getContentAsString();
        assertThat(page).containsOnlyOnce("<dd>bob</dd>"); // Not in the list too
    }

    @Test
    void discoverNeverShowsOtherPeoplesPrivateFields() throws Exception {
        discoverAfterSaving("lastNamePrivate", "linkedinPrivate");

        mockMvc.perform(get("/discover").with(user("bob")))
                .andExpect(content().string(containsString("<dd>Firstname</dd>")))
                .andExpect(content().string(containsString("alice-hub")))
                .andExpect(content().string(not(containsString("Lastname"))))
                .andExpect(content().string(not(containsString("alice-in"))));
    }

    @Test
    void discoverDoesNotListPeopleWhoShareNothing() throws Exception {
        // test-admin has an empty profile, and alice's is all private
        discoverAfterSaving("firstNamePrivate", "lastNamePrivate", "locationPrivate",
                "linkedinPrivate", "githubPrivate");

        mockMvc.perform(get("/discover").with(user("bob")))
                .andExpect(content().string(not(containsString("<dd>alice</dd>"))))
                .andExpect(content().string(not(containsString("<dd>test-admin</dd>"))))
                .andExpect(content().string(containsString("Nobody else is sharing their profile yet.")));
    }

    // ---------- Showing the email ----------

    private void giveEmail(String username, String email) {
        UserAccount account = repository.findByUsername(username).orElseThrow();
        account.setPendingEmail(email);
        account.confirmPendingEmail();
        repository.saveAndFlush(account);
    }

    @Test
    void emailsArePrivateUntilTheUserChoosesToShowThem() throws Exception {
        giveEmail("alice", "alice@example.com");

        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(matchesPattern("(?s).*name=\"emailPrivate\"[^>]* checked=\"checked\".*")));
        for (String viewer : List.of("alice", "bob")) {
            mockMvc.perform(get("/discover").with(user(viewer)))
                    .andExpect(content().string(not(containsString("alice@example.com"))));
        }
        // Having only a private email isn't a reason to be listed
        mockMvc.perform(get("/discover").with(user("bob")))
                .andExpect(content().string(not(containsString("<dd>alice</dd>"))));
    }

    @Test
    void anEmailThatIsNotPrivateIsShownToOthers() throws Exception {
        giveEmail("alice", "a?b=c@example.com");
        save("alice", "", "", "", "", ""); // Without the emailPrivate checkbox ticked

        for (String viewer : List.of("alice", "bob")) {
            mockMvc.perform(get("/discover").with(user(viewer)))
                    .andExpect(content().string(containsString("<dd>alice</dd>")))
                    .andExpect(content().string(containsString(">a?b=c@example.com</a>")))
                    // Escaped, so the address can't add things like a subject to the link
                    .andExpect(content().string(containsString("href=\"mailto:a%3Fb=c@example.com\"")));
        }
    }

    @Test
    void anUnconfirmedEmailIsNeverShown() throws Exception {
        giveEmail("alice", "alice@example.com");
        save("alice", "", "", "", "", "");
        UserAccount alice = repository.findByUsername("alice").orElseThrow();
        alice.setPendingEmail("unconfirmed@example.com");
        repository.saveAndFlush(alice);

        mockMvc.perform(get("/discover").with(user("bob")))
                .andExpect(content().string(containsString("alice@example.com")))
                .andExpect(content().string(not(containsString("unconfirmed@example.com"))));
    }

    @Test
    void theProfileFormCannotChangeTheEmailItself() throws Exception {
        giveEmail("alice", "alice@example.com");

        mockMvc.perform(post("/account/profile").with(user("alice")).with(csrf()).param("email", "other@example.com"))
                .andExpect(redirectedUrl("/account?profileSaved"));

        assertThat(repository.findByUsername("alice").orElseThrow().getEmail()).isEqualTo("alice@example.com");
    }

    @Test
    void anAdminWithoutAnEmailKeepsTheSetting() throws Exception {
        mockMvc.perform(get("/account").with(user("test-admin").roles("ADMIN")))
                .andExpect(content().string(containsString(
                        "<input type=\"hidden\" name=\"emailPrivate\" value=\"true\">")))
                .andExpect(content().string(not(containsString("Make private: Email"))));
    }

    @Test
    void savingNeedsALogin() throws Exception {
        mockMvc.perform(post("/account/profile").with(csrf()).accept(MediaType.TEXT_HTML))
                .andExpect(redirectedUrl("/login"));
    }
}
