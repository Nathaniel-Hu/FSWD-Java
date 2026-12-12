package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Accounts created by a test are removed afterwards
class SignupTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    private static MockHttpServletRequestBuilder signUp(String username, String password, String confirmPassword) {
        return post("/signup").with(csrf()).param("username", username).param("email", username + "@Example.com")
                .param("password", password).param("confirmPassword", confirmPassword);
    }

    @Test
    void signUpPageHasAFormWithACsrfTokenAndRemembersThePage() throws Exception {
        mockMvc.perform(get("/signup").param("from", "/blog"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/signup\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("name=\"from\" value=\"/blog\"")))
                .andExpect(content().string(containsString("href=\"/login?from=/blog\"")))
                .andExpect(content().string(not(containsString("aria-invalid"))));
        mockMvc.perform(get("/login").param("registered", ""))
                .andExpect(content().string(containsString("Your account is ready.")))
                .andExpect(content().string(containsString("href=\"/signup")));
    }

    @Test
    void newAccountsCanLogInAsRegularUsersAndOnlyAHashIsStored() throws Exception {
        // The extra "role" parameter must be ignored
        mockMvc.perform(signUp("Alice", "correct horse", "correct horse").param("role", "ADMIN").param("from", "/blog"))
                .andExpect(redirectedUrlPattern("/login?registered=&from=*blog"));

        UserAccount alice = repository.findByUsername("alice").orElseThrow();
        assertThat(alice.getRole()).isEqualTo(Role.USER);
        assertThat(alice.getEmail()).isEqualTo("alice@example.com");
        assertThat(alice.getPasswordHash()).startsWith("{bcrypt}").doesNotContain("correct horse");

        mockMvc.perform(formLogin("/login").user("ALICE").password("correct horse"))
                .andExpect(authenticated().withUsername("alice").withRoles("USER"));
        mockMvc.perform(formLogin("/login").user("alice").password("wrong"))
                .andExpect(unauthenticated());
        // The hash itself is not a password
        mockMvc.perform(formLogin("/login").user("alice").password(alice.getPasswordHash()))
                .andExpect(unauthenticated());
    }

    @Test
    void takenUsernamesAreRefusedWhateverTheirCase() throws Exception {
        String adminHash = repository.findByUsername("test-admin").orElseThrow().getPasswordHash();

        mockMvc.perform(signUp("Test-Admin", "my-password", "my-password"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("That username is taken.")))
                .andExpect(content().string(not(containsString("my-password"))));

        assertThat(repository.findByUsername("test-admin").orElseThrow().getPasswordHash()).isEqualTo(adminHash);
    }

    @ParameterizedTest
    @CsvSource({
            "al,        long-enough, long-enough, Use 3 to 30 letters",
            "a<b>c,     long-enough, long-enough, Use 3 to 30 letters",
            "alice,     short,       short,       Use at least 8 characters.",
            "alice,     long-enough, different,   The passwords don&#39;t match."
    })
    void invalidValuesAreRefusedWithAMessage(String username, String password, String confirm, String message)
            throws Exception {
        long before = repository.count();

        mockMvc.perform(signUp(username, password, confirm))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(message)));

        assertThat(repository.count()).isEqualTo(before);
    }

    @Test
    void passwordsTooLongForBcryptAndMissingFieldsAreRefused() throws Exception {
        // 40 characters, but 80 bytes
        mockMvc.perform(signUp("alice", "é".repeat(40), "é".repeat(40)))
                .andExpect(content().string(containsString("Use a shorter password")));
        mockMvc.perform(post("/signup").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter a username.")))
                .andExpect(content().string(containsString("Enter a valid email address.")))
                .andExpect(content().string(containsString("Use at least 8 characters.")));
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "alice", "alice@example", "a b@example.com", "a@example.com\nBcc: b@example.com" })
    void invalidEmailsAreRefused(String email) throws Exception {
        mockMvc.perform(signUpWithEmail("alice", email))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter a valid email address.")));
        assertThat(repository.existsByUsername("alice")).isFalse();
    }

    @Test
    void eachEmailCanOnlyBeUsedOnceWhateverItsCase() throws Exception {
        mockMvc.perform(signUpWithEmail("alice", "me@example.com")).andExpect(status().is3xxRedirection());
        mockMvc.perform(signUpWithEmail("bob", "ME@example.com"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("already an account with that email")));
        assertThat(repository.existsByUsername("bob")).isFalse();
    }

    private static MockHttpServletRequestBuilder signUpWithEmail(String username, String email) {
        return post("/signup").with(csrf()).param("username", username).param("email", email)
                .param("password", "long-enough").param("confirmPassword", "long-enough");
    }
}
