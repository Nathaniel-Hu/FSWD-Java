package com.nathanielhu.fswd.user;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The pages for confirming an email address and setting a new password, in Traditional Chinese. English is what
 * SignupTests and PasswordLinkTests check; it's only checked here where a text could have changed by being translated.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Accounts created by a test are removed afterwards
class EmailPasswordTranslationTests {

    private static final Cookie CHINESE = new Cookie("lang", "zh-TW");
    private static final String TOKEN = "a".repeat(43);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    private ResultActions chinese(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.cookie(CHINESE)).andExpect(status().isOk());
    }

    // Alice has signed up with alice@example.com, and been sent a link with TOKEN in it
    private MockHttpSession signedUpAlice() {
        var alice = new UserAccount("alice", "{noop}unused", Role.USER);
        alice.setPendingEmail("alice@example.com");
        alice.setEmailToken(LinkTokens.hash(TOKEN), Instant.now().plus(EmailConfirmationService.LIFETIME));
        repository.saveAndFlush(alice);
        var session = new MockHttpSession();
        session.setAttribute(ConfirmEmailController.UNCONFIRMED_USERNAME, "alice");
        return session;
    }

    // ---------- Confirming an email address ----------

    @Test
    void theCheckEmailPageIsInChinese() throws Exception {
        MockHttpSession session = signedUpAlice();
        chinese(get("/check-email?sent&tooMany").session(session))
                .andExpect(content().string(containsString("<title>確認您的電子郵件</title>")))
                .andExpect(content().string(containsString("<h1>確認您的電子郵件</h1>")))
                // Nothing between the parts, so there's a space only where the message has one
                .andExpect(content().string(containsString(
                        "<span>我們已將連結寄到 </span><strong>alice@example.com</strong><span>。請開啟連結")))
                .andExpect(content().string(containsString("請使用相同的使用者名稱和密碼</span><a href=\"/signup\">重新註冊</a>"
                        + "<span>。</span>")))
                .andExpect(content().string(containsString("我們已寄出新的連結。")))
                .andExpect(content().string(containsString("我們已寄出過多連結，請稍後再試。")))
                .andExpect(content().string(containsString(">再寄一次</button>")))
                .andExpect(content().string(not(containsString("Send again"))));
    }

    @Test
    void theCheckEmailPageKeepsItsEnglishSpaces() throws Exception {
        mockMvc.perform(get("/check-email").session(signedUpAlice()))
                .andExpect(content().string(containsString("<span>We&#39;ve sent a link to </span><strong>"
                        + "alice@example.com</strong><span>. Open it to confirm your address; then you can log in.")))
                .andExpect(content().string(containsString("If the address is wrong, </span><a href=\"/signup\">"
                        + "sign up again</a><span> with the same username and password.</span>")));
    }

    @Test
    void theConfirmEmailPageIsInChinese() throws Exception {
        signedUpAlice();
        chinese(get("/confirm-email").param("token", TOKEN))
                .andExpect(content().string(containsString("<title>確認您的電子郵件</title>")))
                .andExpect(content().string(containsString("<span>請問 </span><strong>alice@example.com</strong>"
                        + "<span> 是否為您帳戶 </span><strong>alice</strong><span> 的電子郵件地址？</span>")))
                .andExpect(content().string(containsString(">是的，確認</button>")));
        mockMvc.perform(get("/confirm-email").param("token", TOKEN))
                .andExpect(content().string(containsString("<span>Is </span><strong>alice@example.com</strong>"
                        + "<span> the email address for your account </span><strong>alice</strong><span>?</span>")));
    }

    @Test
    void aConfirmLinkThatDoesntWorkIsExplainedInChinese() throws Exception {
        chinese(get("/confirm-email").param("token", "wrong"))
                .andExpect(content().string(containsString("此連結已失效。如果您已確認過電子郵件地址，直接</span>"
                        + "<a href=\"/login?from=/blog\">登入</a><span>即可。")))
                .andExpect(content().string(not(containsString("是的，確認"))));
    }

    // ---------- Setting a new password ----------

    @Test
    void theForgotPasswordPageIsInChinese() throws Exception {
        chinese(get("/forgot-password"))
                .andExpect(content().string(containsString("<title>忘記密碼？</title>")))
                .andExpect(content().string(containsString("<h1>忘記密碼？</h1>")))
                .andExpect(content().string(containsString("請輸入您帳戶的電子郵件地址，以取得設定新密碼的連結。")))
                .andExpect(content().string(containsString("<span>電子郵件</span>")))
                .andExpect(content().string(containsString(">寄送連結</button>")));
        chinese(get("/forgot-password?sent"))
                .andExpect(content().string(containsString("我們已將設定新密碼的連結寄到該地址。沒收到嗎？")))
                .andExpect(content().string(not(containsString("請輸入您帳戶的電子郵件地址"))));
    }

    @Test
    void aPasswordLinkThatDoesntWorkIsExplainedInChineseWithItsLifetime() throws Exception {
        chinese(get("/new-password").param("token", "wrong"))
                .andExpect(content().string(containsString("<title>設定新密碼</title>")))
                .andExpect(content().string(containsString("<h1>設定新密碼</h1>")))
                .andExpect(content().string(containsString("<span>此連結已失效。連結只能使用一次，並會在 30 分鐘後失效。</span>"
                        + "<a href=\"/forgot-password\">取得新的連結</a>")));
        mockMvc.perform(get("/new-password").param("token", "wrong"))
                .andExpect(content().string(containsString("<span>This link doesn&#39;t work any more. Links can be "
                        + "used once, and expire after 30 minutes. </span><a href=\"/forgot-password\">")));
    }

    @Test
    void theNewPasswordFormIsInChinese() throws Exception {
        var bob = new UserAccount("bob", "{noop}unused", Role.USER);
        bob.setPasswordToken(LinkTokens.hash(TOKEN), Instant.now().plus(PasswordLinkService.LIFETIME));
        repository.saveAndFlush(bob);

        chinese(get("/new-password").param("token", TOKEN))
                .andExpect(content().string(containsString(">設定密碼</button>")))
                .andExpect(content().string(not(containsString("此連結已失效"))));
    }
}
