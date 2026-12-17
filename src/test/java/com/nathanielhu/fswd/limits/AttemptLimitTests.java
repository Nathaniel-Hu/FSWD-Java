package com.nathanielhu.fswd.limits;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.nathanielhu.fswd.user.Role;
import com.nathanielhu.fswd.user.UserAccount;
import com.nathanielhu.fswd.user.UserAccountRepository;

// The limits in the real app. Each test uses its own IP address, because the counts are kept
// between tests.
@SpringBootTest(properties = { "limits.login.attempts=5", "limits.signup.attempts=5" })
@AutoConfigureMockMvc
@Transactional
class AttemptLimitTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private static RequestPostProcessor from(String ipAddress) {
        return request -> {
            request.setRemoteAddr(ipAddress);
            return request;
        };
    }

    private ResultActions logIn(String ipAddress, String username, String password) throws Exception {
        return mockMvc.perform(post("/login").with(from(ipAddress)).with(csrf())
                .param("username", username).param("password", password));
    }

    private ResultActions basicAuth(String ipAddress, String password) throws Exception {
        return mockMvc.perform(delete("/api/posts/999999").with(from(ipAddress))
                .with(httpBasic("test-admin", password)));
    }

    private ResultActions signUp(String ipAddress, String username, String email) throws Exception {
        return mockMvc.perform(post("/signup").with(from(ipAddress)).with(csrf())
                .param("username", username).param("email", email)
                .param("password", "Passw0rd!").param("confirmPassword", "Passw0rd!"));
    }

    // ---------- Logging in ----------

    @Test
    void afterFiveWrongPasswordsEvenTheRightOneIsRefusedFromThatAddressOnly() throws Exception {
        for (int i = 0; i < 5; i++) {
            // Different usernames count together
            logIn("10.0.0.1", (i % 2 == 0) ? "test-admin" : "nobody" + i, "wrong").andExpect(unauthenticated());
        }
        logIn("10.0.0.1", "test-admin", "test-password").andExpect(unauthenticated());

        mockMvc.perform(get("/login").param("error", "").with(from("10.0.0.1")))
                .andExpect(content().string(containsString("Too many failed logins.")))
                .andExpect(content().string(containsString("15 minutes")))
                .andExpect(content().string(not(containsString("Wrong username or password."))));

        logIn("10.0.0.2", "test-admin", "test-password").andExpect(authenticated());
        mockMvc.perform(get("/login").param("error", "").with(from("10.0.0.2")))
                .andExpect(content().string(containsString("Wrong username or password.")));
    }

    @Test
    void successfulLoginsDoNotCountAndDoNotClearTheCount() throws Exception {
        for (int i = 0; i < 4; i++) {
            logIn("10.0.0.3", "test-admin", "wrong").andExpect(unauthenticated());
            logIn("10.0.0.3", "test-admin", "test-password").andExpect(authenticated());
            logIn("10.0.0.3", "test-admin", "test-password").andExpect(authenticated());
        }
        logIn("10.0.0.3", "test-admin", "wrong");
        logIn("10.0.0.3", "test-admin", "test-password").andExpect(unauthenticated());
    }

    @Test
    void basicAuthSharesTheLimitAndGetsA429() throws Exception {
        for (int i = 0; i < 3; i++) {
            basicAuth("10.0.0.4", "wrong").andExpect(status().isUnauthorized());
        }
        basicAuth("10.0.0.4", "test-password").andExpect(status().isNotFound()); // Logged in; no such post
        logIn("10.0.0.4", "test-admin", "wrong");
        logIn("10.0.0.4", "test-admin", "wrong");

        basicAuth("10.0.0.4", "test-password")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", matchesPattern("[89]\\d\\d")));
        // Pages that don't need a login still work
        mockMvc.perform(get("/blog").with(from("10.0.0.4"))).andExpect(status().isOk());
    }

    @Test
    void aMadeUpForwardedAddressDoesNotGetAroundTheLimit() throws Exception {
        for (int i = 0; i < 6; i++) {
            mockMvc.perform(post("/login").with(from("10.0.0.5")).with(csrf())
                    .header("X-Forwarded-For", "9.9.9." + i)
                    .param("username", "test-admin").param("password", (i < 5) ? "wrong" : "test-password"))
                    .andExpect(unauthenticated());
        }
    }

    @Test
    void wrongPasswordsOnTheAccountPageCountToo() throws Exception {
        repository.save(new UserAccount("alice", passwordEncoder.encode("Passw0rd!"), Role.USER));
        for (int i = 0; i < 6; i++) {
            mockMvc.perform(post("/account/email").with(from("10.0.0.6")).with(user("alice")).with(csrf())
                            .param("email", "alice@example.com")
                            .param("currentPassword", (i < 5) ? "wrong" : "Passw0rd!"))
                    .andExpect(content().string(containsString(
                            (i < 5) ? "Wrong password." : "Too many wrong passwords.")));
        }
        assertThat(repository.findByUsername("alice").orElseThrow().getPendingEmail()).isNull();
    }

    // ---------- Signing up ----------

    @Test
    void theSixthSignUpFromAnAddressIsRefused() throws Exception {
        for (int i = 0; i < 5; i++) {
            signUp("10.0.1.1", "user" + i, "user" + i + "@example.com").andExpect(status().is3xxRedirection());
        }
        signUp("10.0.1.1", "user5", "user5@example.com")
                .andExpect(status().isTooManyRequests())
                .andExpect(content().string(containsString("Too many sign-ups.")))
                .andExpect(content().string(containsString("60 minutes")))
                .andExpect(content().string(containsString("value=\"user5\"")));
        assertThat(repository.findByUsername("user5")).isEmpty();

        signUp("10.0.1.2", "user5", "user5@example.com").andExpect(status().is3xxRedirection());
    }

    @Test
    void formMistakesDoNotCountButTakenUsernamesDo() throws Exception {
        for (int i = 0; i < 10; i++) {
            signUp("10.0.1.3", "x", "nonsense").andExpect(status().isOk());
        }
        for (int i = 0; i < 5; i++) {
            signUp("10.0.1.3", "test-admin", "a@example.com").andExpect(status().isOk());
        }
        signUp("10.0.1.3", "someone", "a@example.com").andExpect(status().isTooManyRequests());
    }

    @Test
    void sendingTheLinkAgainCountsAsASignUp() throws Exception {
        MockHttpSession session = (MockHttpSession) signUp("10.0.1.4", "alice", "alice@example.com")
                .andReturn().getRequest().getSession();
        // Too soon after the first link, so nothing is sent and nothing counts
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/check-email").session(session).with(from("10.0.1.4")).with(csrf()))
                    .andExpect(header().string("Location", "/check-email?sent"));
        }
        for (int i = 0; i < 4; i++) {
            signUp("10.0.1.4", "test-admin", "a@example.com");
        }
        mockMvc.perform(post("/check-email").session(session).with(from("10.0.1.4")).with(csrf()))
                .andExpect(header().string("Location", "/check-email?tooMany"));
    }
}
