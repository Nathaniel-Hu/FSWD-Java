package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

// Signing up and confirming the email address, with the real security rules but a fake mail
// server connection that records the emails. (Which values are allowed: see RequirementTests.)
@SpringBootTest(properties = { "spring.mail.host=mail.example", "app.mail-from=site@example.com" })
@AutoConfigureMockMvc
@Transactional // Accounts created by a test are removed afterwards
class SignupTests {

    private static final String PASSWORD = "Correct-h0rse";
    private static final Pattern LINK = Pattern.compile("https://site\\.example/confirm-email\\?token=([\\w-]{43})\\s");

    @MockitoBean
    private JavaMailSender mailSender;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private ResultActions signUp(String username, String email, String password) throws Exception {
        return mockMvc.perform(post("/signup").with(csrf()).param("username", username).param("email", email)
                .param("password", password).param("confirmPassword", password)
                .param("role", "ADMIN")); // Must be ignored
    }

    private ResultActions logIn(String username, String password) throws Exception {
        return mockMvc.perform(formLogin("/login").user(username).password(password));
    }

    private ResultActions confirm(String token) throws Exception {
        return mockMvc.perform(post("/confirm-email").with(csrf()).param("token", token));
    }

    // Waits for the one email sent so far and returns the token from its link
    private String tokenFromEmailTo(String address) {
        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5000)).send(message.capture());
        clearInvocations(mailSender);
        assertThat(message.getValue().getTo()).containsExactly(address);
        Matcher link = LINK.matcher(message.getValue().getText());
        assertThat(link.find()).isTrue();
        return link.group(1);
    }

    private void assertNoEmailIsSent() {
        verify(mailSender, after(300).never()).send(any(SimpleMailMessage.class));
    }

    private UserAccount account(String username) {
        return repository.findByUsername(username).orElseThrow();
    }

    private void saveConfirmedUser(String username, String email) {
        UserAccount account = new UserAccount(username, passwordEncoder.encode(PASSWORD), Role.USER);
        if (email != null) {
            account.setPendingEmail(email);
            account.confirmPendingEmail();
        }
        repository.saveAndFlush(account);
    }

    private void pretendLinkWasSent(String username, String token, Duration ago) {
        account(username).setEmailToken(LinkTokens.hash(token),
                Instant.now().minus(ago).plus(EmailConfirmationService.LIFETIME));
        repository.flush();
    }

    // ---------- Signing up ----------

    @Test
    void signUpPageListsTheRequirements() throws Exception {
        ResultActions page = mockMvc.perform(get("/signup").param("from", "/blog"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("href=\"/login?from=/blog\"")))
                .andExpect(content().string(containsString("src=\"/js/requirements.js\"")))
                .andExpect(content().string(not(containsString("aria-invalid"))));
        for (var requirements : List.of(Requirement.USERNAME, Requirement.EMAIL, Requirement.PASSWORD)) {
            for (Requirement requirement : requirements) {
                page.andExpect(content().string(containsString("<span>" + requirement.text() + "</span>")));
            }
        }
    }

    @Test
    void newUsersCanOnlyLogInAfterConfirmingTheirEmail() throws Exception {
        signUp("Alice", "Alice@Example.com", PASSWORD).andExpect(redirectedUrl("/check-email"));
        String token = tokenFromEmailTo("alice@example.com");

        assertThat(account("alice").getRole()).isEqualTo(Role.USER);
        assertThat(account("alice").getPasswordHash()).startsWith("{bcrypt}").doesNotContain(PASSWORD);
        assertThat(account("alice").getEmail()).isNull();
        assertThat(repository.findByEmailTokenHash(token)).isEmpty(); // Only its hash is stored

        logIn("alice", PASSWORD).andExpect(unauthenticated()).andExpect(redirectedUrl("/check-email"));
        mockMvc.perform(post("/api/posts/1/comments").with(httpBasic("alice", PASSWORD)))
                .andExpect(status().isUnauthorized());

        // Opening the link isn't enough, only the button confirms
        mockMvc.perform(get("/confirm-email").param("token", token))
                .andExpect(content().string(containsString("alice@example.com")))
                .andExpect(content().string(containsString("name=\"token\" value=\"" + token + "\"")))
                .andExpect(header().string("Referrer-Policy", "no-referrer"));
        logIn("alice", PASSWORD).andExpect(unauthenticated());

        confirm(token).andExpect(redirectedUrl("/login?emailConfirmed&from=/blog"));
        assertThat(account("alice").getEmail()).isEqualTo("alice@example.com");
        logIn("ALICE", PASSWORD).andExpect(authenticated().withUsername("alice").withRoles("USER"));
        // The hash itself is not a password
        logIn("alice", account("alice").getPasswordHash()).andExpect(unauthenticated());

        confirm(token).andExpect(content().string(containsString("This link doesn&#39;t work any more")));
    }

    @Test
    void invalidValuesAreRefusedOnTheForm() throws Exception {
        signUp("a<b>c", "nonsense", "short")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"a&lt;b&gt;c\"")))
                .andExpect(content().string(containsString("Still needed: A valid address")))
                .andExpect(content().string(containsString(
                        "Still needed: 8 to 72 characters; At least 1 uppercase letter")))
                .andExpect(content().string(not(containsString("value=\"short\""))));
        mockMvc.perform(post("/signup").with(csrf())).andExpect(status().isOk());
        assertNoEmailIsSent();
    }

    @Test
    void takenUsernamesAndEmailsAreRefusedWhateverTheirCase() throws Exception {
        saveConfirmedUser("alice", "alice@example.com");

        signUp("ALICE", "other@example.com", PASSWORD)
                .andExpect(content().string(containsString("That username is taken.")));
        signUp("Test-Admin", "other@example.com", "test-Passw0rd")
                .andExpect(content().string(containsString("That username is taken.")));
        signUp("bob", "ALICE@example.com", PASSWORD)
                .andExpect(content().string(containsString("already an account with that email")));
        assertThat(repository.findByUsername("bob")).isEmpty();
        assertNoEmailIsSent();
    }

    // ---------- Before the email is confirmed ----------

    @Test
    void aWrongPasswordDoesNotRevealThatAnAccountIsUnconfirmed() throws Exception {
        signUp("alice", "alice@example.com", PASSWORD);
        logIn("alice", "wrong").andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void theLinkCanBeSentAgainAfterAMinuteByWhoeverKnowsThePassword() throws Exception {
        signUp("alice", "alice@example.com", PASSWORD);
        String first = tokenFromEmailTo("alice@example.com");
        MockHttpSession session = (MockHttpSession) logIn("alice", PASSWORD).andReturn().getRequest().getSession();

        mockMvc.perform(get("/check-email").session(session))
                .andExpect(content().string(containsString("alice@example.com")));
        mockMvc.perform(post("/check-email").session(session).with(csrf()))
                .andExpect(redirectedUrl("/check-email?sent"));
        assertNoEmailIsSent();

        pretendLinkWasSent("alice", first, Duration.ofMinutes(2));
        mockMvc.perform(post("/check-email").with(csrf())); // Someone else
        assertNoEmailIsSent();
        mockMvc.perform(post("/check-email").session(session).with(csrf()));
        String second = tokenFromEmailTo("alice@example.com");

        confirm(first).andExpect(status().isOk());
        confirm(second).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/check-email").session(session)).andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/check-email")).andExpect(redirectedUrl("/login"));
    }

    @Test
    void signingUpAgainWithTheSamePasswordCorrectsAMistypedEmail() throws Exception {
        signUp("alice", "typo@example.com", PASSWORD);
        String oldToken = tokenFromEmailTo("typo@example.com");

        signUp("alice", "stranger@example.com", "Other-passw0rd")
                .andExpect(content().string(containsString("That username is taken.")));
        signUp("alice", "alice@example.com", PASSWORD).andExpect(redirectedUrl("/check-email"));
        String newToken = tokenFromEmailTo("alice@example.com");

        confirm(oldToken).andExpect(status().isOk());
        confirm(newToken).andExpect(status().is3xxRedirection());
        assertThat(account("alice").getEmail()).isEqualTo("alice@example.com");
    }

    @Test
    void expiredLinksDoNotWorkAndFreeTheUsername() throws Exception {
        signUp("alice", "alice@example.com", PASSWORD);
        String token = tokenFromEmailTo("alice@example.com");
        pretendLinkWasSent("alice", token, EmailConfirmationService.LIFETIME.plusSeconds(1));

        confirm(token).andExpect(status().isOk());
        signUp("alice", "new@example.com", "Other-passw0rd").andExpect(redirectedUrl("/check-email"));
        confirm(tokenFromEmailTo("new@example.com"));
        logIn("alice", "Other-passw0rd").andExpect(authenticated());
        logIn("alice", PASSWORD).andExpect(unauthenticated());
    }

    @Test
    void anUnconfirmedEmailDoesNotBlockItsRealOwner() throws Exception {
        signUp("squatter", "alice@example.com", PASSWORD);
        String squatterToken = tokenFromEmailTo("alice@example.com");
        signUp("alice", "alice@example.com", PASSWORD).andExpect(redirectedUrl("/check-email"));

        confirm(tokenFromEmailTo("alice@example.com")).andExpect(status().is3xxRedirection());
        confirm(squatterToken).andExpect(status().isOk());
        logIn("squatter", PASSWORD).andExpect(unauthenticated());
    }

    @Test
    void unconfirmedAccountsCannotGetPasswordLinks() throws Exception {
        signUp("alice", "alice@example.com", PASSWORD);
        tokenFromEmailTo("alice@example.com");
        mockMvc.perform(post("/forgot-password").with(csrf()).param("email", "alice@example.com"));
        assertNoEmailIsSent();
    }

    // ---------- Changing the email on the account page ----------

    private ResultActions changeEmail(String username, String email, String password) throws Exception {
        return mockMvc.perform(post("/account/email").with(user(username)).with(csrf())
                .param("email", email).param("currentPassword", password));
    }

    @Test
    void aChangedEmailTakesEffectOnceConfirmed() throws Exception {
        saveConfirmedUser("alice", "alice@example.com");
        account("alice").setPasswordToken(LinkTokens.hash("old-link"), Instant.now().plusSeconds(600));

        changeEmail("alice", "New@example.com", PASSWORD).andExpect(redirectedUrl("/account"));
        String token = tokenFromEmailTo("new@example.com");
        assertThat(account("alice").getEmail()).isEqualTo("alice@example.com");
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(containsString("new@example.com")));
        logIn("alice", PASSWORD).andExpect(authenticated()); // Still works in the meantime

        changeEmail("alice", "another@example.com", PASSWORD)
                .andExpect(content().string(containsString("Wait a minute")));

        mockMvc.perform(post("/confirm-email").with(user("alice")).with(csrf()).param("token", token))
                .andExpect(redirectedUrl("/account?emailConfirmed"));
        assertThat(account("alice").getEmail()).isEqualTo("new@example.com");
        // A password link sent to the old address no longer works
        assertThat(repository.findByPasswordTokenHash(LinkTokens.hash("old-link"))).isEmpty();
    }

    @Test
    void changingTheEmailNeedsTheCurrentPasswordAndAValidFreeAddress() throws Exception {
        saveConfirmedUser("alice", "alice@example.com");
        saveConfirmedUser("bob", "bob@example.com");

        changeEmail("alice", "new@example.com", "wrong").andExpect(content().string(containsString("Wrong password.")));
        changeEmail("alice", "nonsense", PASSWORD).andExpect(content().string(containsString("A valid address")));
        changeEmail("alice", "BOB@example.com", PASSWORD)
                .andExpect(content().string(containsString("already an account with that email")));
        assertThat(account("alice").getPendingEmail()).isNull();
        assertNoEmailIsSent();
    }

    @Test
    void accountsFromBeforeEmailsCanLogInAndAddOne() throws Exception {
        saveConfirmedUser("carol", null);
        logIn("carol", PASSWORD).andExpect(authenticated());

        mockMvc.perform(get("/account").with(user("carol")))
                .andExpect(content().string(containsString("Add an email address")))
                .andExpect(content().string(not(containsString("Email me a link"))));
        changeEmail("carol", "carol@example.com", PASSWORD).andExpect(redirectedUrl("/account"));
        confirm(tokenFromEmailTo("carol@example.com"));
        assertThat(account("carol").getEmail()).isEqualTo("carol@example.com");
    }
}
