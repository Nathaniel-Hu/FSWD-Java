package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

// The whole flow with the real security rules, but a fake mail server connection that records
// the emails. They're sent in the background, so the tests wait for them with timeout().
@SpringBootTest(properties = { "spring.mail.host=mail.example", "app.mail-from=site@example.com" })
@AutoConfigureMockMvc
@Transactional
class PasswordLinkTests {

    private static final Pattern LINK = Pattern.compile("https://site\\.example/new-password\\?token=([\\w-]{43})\\s");

    @MockitoBean
    private JavaMailSender mailSender;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    @Autowired
    private UserAccountService accounts;

    @BeforeEach
    void createAlice() {
        accounts.signUp("alice", "alice@example.com", "old-password");
    }

    private UserAccount alice() {
        return repository.findByUsername("alice").orElseThrow();
    }

    private ResultActions forgotPassword(String email) throws Exception {
        return mockMvc.perform(post("/forgot-password").with(csrf()).param("email", email));
    }

    private ResultActions setPassword(String token, String password) throws Exception {
        return mockMvc.perform(post("/new-password").with(csrf())
                .param("token", token).param("password", password).param("confirmPassword", password));
    }

    // Waits for the one email sent so far and returns the token from its link
    private String tokenFromEmail() {
        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5000)).send(message.capture());
        clearInvocations(mailSender);
        assertThat(message.getValue().getTo()).containsExactly("alice@example.com");
        assertThat(message.getValue().getFrom()).isEqualTo("site@example.com");
        Matcher link = LINK.matcher(message.getValue().getText());
        assertThat(link.find()).isTrue();
        return link.group(1);
    }

    private void assertNoEmailIsSent() {
        verify(mailSender, after(300).never()).send(any(SimpleMailMessage.class));
    }

    private void assertPasswordIs(String password) throws Exception {
        mockMvc.perform(formLogin("/login").user("alice").password(password)).andExpect(authenticated());
    }

    // ---------- Forgot password ----------

    @Test
    void emailedLinkSetsANewPasswordOnce() throws Exception {
        forgotPassword(" ALICE@example.com ").andExpect(redirectedUrl("/forgot-password?sent"));
        String token = tokenFromEmail();

        // Opening the link (even twice) doesn't use it up
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(get("/new-password").param("token", token))
                    .andExpect(content().string(containsString("name=\"token\" value=\"" + token + "\"")))
                    .andExpect(header().string("Referrer-Policy", "no-referrer"));
        }
        setPassword(token, "new-password").andExpect(redirectedUrl("/login?passwordChanged"));

        assertPasswordIs("new-password");
        mockMvc.perform(formLogin("/login").user("alice").password("old-password")).andExpect(unauthenticated());

        setPassword(token, "third-password").andExpect(content().string(containsString("This link doesn't work")));
        assertPasswordIs("new-password");
    }

    @Test
    void onlyAHashOfTheTokenIsStored() throws Exception {
        forgotPassword("alice@example.com");
        String token = tokenFromEmail();

        assertThat(repository.findByPasswordTokenHash(token)).isEmpty();
        assertThat(repository.findByPasswordTokenHash(PasswordLinkService.hash(token))).contains(alice());
    }

    @Test
    void unknownEmailsGetTheSameAnswerButNoEmail() throws Exception {
        forgotPassword("nobody@example.com").andExpect(redirectedUrl("/forgot-password?sent"));
        forgotPassword("").andExpect(redirectedUrl("/forgot-password?sent"));
        assertNoEmailIsSent();
    }

    @Test
    void theLinkIgnoresTheRequestsHostHeader() throws Exception {
        mockMvc.perform(post("/forgot-password").with(csrf()).param("email", "alice@example.com")
                .header("Host", "evil.example").header("X-Forwarded-Host", "evil.example"));
        tokenFromEmail(); // Checks that the link starts with https://site.example
    }

    @Test
    void askingAgainWithinAMinuteSendsNothingAndLaterReplacesTheLink() throws Exception {
        forgotPassword("alice@example.com");
        String first = tokenFromEmail();
        forgotPassword("alice@example.com").andExpect(redirectedUrl("/forgot-password?sent"));
        assertNoEmailIsSent();

        // As if the first link was sent two minutes ago
        alice().setPasswordToken(PasswordLinkService.hash(first),
                Instant.now().plus(PasswordLinkService.LIFETIME).minus(Duration.ofMinutes(2)));
        forgotPassword("alice@example.com");
        String second = tokenFromEmail();

        setPassword(first, "new-password").andExpect(status().isOk());
        setPassword(second, "new-password").andExpect(redirectedUrl("/login?passwordChanged"));
    }

    @Test
    void expiredWrongAndMissingTokensDoNotWork() throws Exception {
        alice().setPasswordToken(PasswordLinkService.hash("expired"), Instant.now().minusSeconds(1));

        for (String token : new String[] { "expired", "wrong", "" }) {
            mockMvc.perform(get("/new-password").param("token", token))
                    .andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("name=\"password\""))));
            setPassword(token, "new-password").andExpect(status().isOk());
        }
        mockMvc.perform(get("/new-password")).andExpect(status().isOk());
        assertPasswordIs("old-password");
    }

    @Test
    void anInvalidNewPasswordCanBeCorrectedWithTheSameLink() throws Exception {
        forgotPassword("alice@example.com");
        String token = tokenFromEmail();

        setPassword(token, "short")
                .andExpect(content().string(containsString("Use at least 8 characters.")))
                .andExpect(content().string(containsString("name=\"token\" value=\"" + token + "\"")));
        setPassword(token, "new-password").andExpect(redirectedUrl("/login?passwordChanged"));
    }

    @Test
    void theAdminCannotUseEmailedLinks() throws Exception {
        UserAccount admin = repository.findByUsername("test-admin").orElseThrow();
        admin.setEmail("admin@example.com");
        forgotPassword("admin@example.com").andExpect(redirectedUrl("/forgot-password?sent"));
        assertNoEmailIsSent();

        admin.setPasswordToken(PasswordLinkService.hash("token"), Instant.now().plusSeconds(60));
        setPassword("token", "new-password").andExpect(status().isOk());
        mockMvc.perform(formLogin("/login").user("test-admin").password("test-password")).andExpect(authenticated());
    }

    @Test
    void changingThePasswordLogsTheUserOutEverywhere() throws Exception {
        MockHttpSession aliceSession = logIn("alice", "old-password");
        MockHttpSession adminSession = logIn("test-admin", "test-password");
        mockMvc.perform(get("/account").session(aliceSession)).andExpect(status().isOk());

        forgotPassword("alice@example.com");
        setPassword(tokenFromEmail(), "new-password");

        mockMvc.perform(get("/account").session(aliceSession)).andExpect(redirectedUrl("/login?sessionEnded"));
        mockMvc.perform(get("/account").session(adminSession)).andExpect(status().isOk());
    }

    @Test
    void apiRequestsFromAnEndedSessionGetA401() throws Exception {
        MockHttpSession session = logIn("alice", "old-password");
        forgotPassword("alice@example.com");
        setPassword(tokenFromEmail(), "new-password");

        mockMvc.perform(get("/api/posts").session(session)).andExpect(status().isUnauthorized());
    }

    private MockHttpSession logIn(String username, String password) throws Exception {
        return (MockHttpSession) mockMvc.perform(formLogin("/login").user(username).password(password))
                .andExpect(authenticated())
                .andReturn().getRequest().getSession(false);
    }

    // ---------- The account page ----------

    @Test
    void accountPageNeedsALogin() throws Exception {
        // Accept: text/html like a browser, so a missing login redirects instead of returning 401
        for (var request : List.of(get("/account"), post("/account/password-link"), post("/account/email"))) {
            mockMvc.perform(request.with(csrf()).accept(MediaType.TEXT_HTML))
                    .andExpect(redirectedUrl("/login"));
        }
    }

    @Test
    void loggedInUsersCanGetALinkToChangeTheirPassword() throws Exception {
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(containsString("alice@example.com")));
        mockMvc.perform(post("/account/password-link").with(user("alice")).with(csrf()))
                .andExpect(redirectedUrl("/account?sent"));

        setPassword(tokenFromEmail(), "new-password").andExpect(redirectedUrl("/login?passwordChanged"));
        assertPasswordIs("new-password");
    }

    @Test
    void changingTheEmailNeedsTheCurrentPasswordAndCancelsOldLinks() throws Exception {
        forgotPassword("alice@example.com");
        String token = tokenFromEmail();

        changeEmail("new@example.com", "wrong").andExpect(content().string(containsString("Wrong password.")));
        assertThat(alice().getEmail()).isEqualTo("alice@example.com");

        changeEmail("New@example.com", "old-password").andExpect(redirectedUrl("/account?emailChanged"));
        assertThat(alice().getEmail()).isEqualTo("new@example.com");
        setPassword(token, "new-password").andExpect(status().isOk());
        assertPasswordIs("old-password");
    }

    @Test
    void changingTheEmailToAnInvalidOrTakenOneIsRefused() throws Exception {
        accounts.signUp("bob", "bob@example.com", "bob-password");

        changeEmail("nonsense", "old-password")
                .andExpect(content().string(containsString("Enter a valid email address.")));
        changeEmail("BOB@example.com", "old-password")
                .andExpect(content().string(containsString("already an account with that email")));
        assertThat(alice().getEmail()).isEqualTo("alice@example.com");
    }

    private ResultActions changeEmail(String email, String currentPassword) throws Exception {
        return mockMvc.perform(post("/account/email").with(user("alice")).with(csrf())
                .param("email", email).param("currentPassword", currentPassword));
    }

    @Test
    void accountsFromBeforeEmailsCanAddOne() throws Exception {
        repository.saveAndFlush(new UserAccount("carol", alice().getPasswordHash(), Role.USER));

        mockMvc.perform(get("/account").with(user("carol")))
                .andExpect(content().string(containsString("Add an email address")))
                .andExpect(content().string(not(containsString("Email me a link"))));
        mockMvc.perform(post("/account/email").with(user("carol")).with(csrf())
                        .param("email", "carol@example.com").param("currentPassword", "old-password"))
                .andExpect(redirectedUrl("/account?emailChanged"));
    }

    @Test
    void adminAccountPageExplainsWhereThePasswordIsSet() throws Exception {
        mockMvc.perform(get("/account").with(user("test-admin").roles("ADMIN")))
                .andExpect(content().string(containsString("ADMIN_PASSWORD")))
                .andExpect(content().string(not(containsString("action=\"/account"))));
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }
}
