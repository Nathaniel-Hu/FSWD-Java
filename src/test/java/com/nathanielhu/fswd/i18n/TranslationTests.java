package com.nathanielhu.fswd.i18n;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.MessageSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The text of the pages that have been translated: the nav bar, footer, home page, Log in and Sign up. */
@SpringBootTest
@AutoConfigureMockMvc
class TranslationTests {

    private static final Cookie CHINESE = new Cookie("lang", "zh-TW");
    private static final Pattern MESSAGE_KEY = Pattern.compile("#\\{([A-Za-z0-9_.\\-]+)");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MessageSource messages;

    private ResultActions chinese(String path) throws Exception {
        return mockMvc.perform(get(path).cookie(CHINESE)).andExpect(status().isOk());
    }

    private String message(Locale locale, String key, Object... arguments) {
        return messages.getMessage(key, arguments, locale);
    }

    // ---------- The templates only use messages that exist ----------

    @Test
    void everyMessageUsedInATemplateIsInBothLanguages() throws IOException {
        Set<String> used = new TreeSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources/templates"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".html")).toList()) {
                MESSAGE_KEY.matcher(Files.readString(file, StandardCharsets.UTF_8)).results()
                        .forEach(match -> used.add(match.group(1)));
            }
        }

        assertThat(used).isNotEmpty();
        for (String key : used) {
            for (Locale locale : new Locale[] { SupportedLocales.ENGLISH, SupportedLocales.TRADITIONAL_CHINESE }) {
                // Throws NoSuchMessageException for a key the language doesn't have (a number fits any argument)
                assertThat(message(locale, key, 2, 2)).as("%s in %s", key, locale).isNotBlank();
            }
        }
    }

    // ---------- Nav bar, footer and theme button ----------

    @Test
    void theNavBarIsInChinese() throws Exception {
        chinese("/")
                .andExpect(content().string(containsString(">首頁</a>")))
                .andExpect(content().string(containsString(">專案</a>")))
                .andExpect(content().string(containsString(">部落格</a>")))
                .andExpect(content().string(containsString(">履歷</a>")))
                .andExpect(content().string(containsString(">經文</a>")))
                .andExpect(content().string(containsString("aria-label=\"主選單\"")))
                .andExpect(content().string(containsString(">登入</a>")))
                .andExpect(content().string(not(containsString(">Projects</a>"))))
                .andExpect(content().string(not(containsString(">Log in</a>"))))
                .andExpect(content().string(not(containsString("Toggle theme"))));
    }

    @Test
    void theNavBarStaysEnglishByDefault() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(content().string(containsString(">Home</a>")))
                .andExpect(content().string(containsString(">Projects</a>")))
                .andExpect(content().string(containsString("aria-label=\"Main\"")))
                .andExpect(content().string(containsString("Toggle theme")))
                .andExpect(content().string(not(containsString("首頁"))));
    }

    @Test
    void theLoggedInNavBarIsInChinese() throws Exception {
        mockMvc.perform(get("/").cookie(CHINESE).with(user("alice")))
                .andExpect(content().string(containsString(">探索</a>")))
                .andExpect(content().string(containsString(">我的帳戶</a>")))
                .andExpect(content().string(containsString(">登出</button>")))
                .andExpect(content().string(containsString("title=\"已登入：alice\"")))
                .andExpect(content().string(not(containsString("Log out"))));
        mockMvc.perform(get("/").with(user("alice")))
                .andExpect(content().string(containsString("title=\"Logged in as alice\"")));
    }

    @Test
    void theThemeButtonGetsItsWordsInTheLanguageOfThePage() throws Exception {
        chinese("/")
                .andExpect(content().string(containsString("data-light=\"☀️ 淺色\"")))
                .andExpect(content().string(containsString("data-dark=\"🌙 深色\"")))
                .andExpect(content().string(containsString("data-to-light=\"切換為淺色模式\"")))
                .andExpect(content().string(containsString("data-to-dark=\"切換為深色模式\"")));
        mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("data-light=\"☀️ Light\"")))
                .andExpect(content().string(containsString("data-to-dark=\"Switch to dark mode\"")));
    }

    @Test
    void theFooterIsInChinese() throws Exception {
        chinese("/")
                .andExpect(content().string(containsString("<h2>聯絡我</h2>")))
                .andExpect(content().string(containsString("電子郵件：")))
                .andExpect(content().string(containsString("GitHub：")))
                .andExpect(content().string(not(containsString("Contact Me"))));
        mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("<h2>Contact Me</h2>")))
                .andExpect(content().string(containsString("GitHub:")));
    }

    @Test
    void everyPageHasTheTranslatedNavBarAndFooter() throws Exception {
        for (String path : new String[] { "/projects", "/blog", "/resume", "/scripture", "/login", "/signup",
                "/forgot-password" }) {
            chinese(path)
                    .andExpect(content().string(containsString(">首頁</a>")))
                    .andExpect(content().string(containsString("<h2>聯絡我</h2>")));
        }
    }

    // ---------- Home page ----------

    @Test
    void theHomePageHeadingsAreInChinese() throws Exception {
        chinese("/")
                .andExpect(content().string(containsString("<h2>關於我</h2>")))
                .andExpect(content().string(containsString("<h2>了解更多</h2>")));
        mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("<h2>About Me</h2>")))
                .andExpect(content().string(containsString("<h2>Learn More</h2>")));
    }

    // ---------- Log in and Sign up ----------

    @Test
    void theLoginPageIsInChinese() throws Exception {
        chinese("/login?error")
                .andExpect(content().string(containsString("<title>登入</title>")))
                .andExpect(content().string(containsString("<h1>登入</h1>")))
                .andExpect(content().string(containsString("使用者名稱或密碼錯誤。")))
                .andExpect(content().string(containsString("<span>使用者名稱</span>")))
                .andExpect(content().string(containsString("<span>密碼</span>")))
                .andExpect(content().string(containsString("忘記密碼？")))
                .andExpect(content().string(containsString("還沒有帳戶嗎？")))
                .andExpect(content().string(containsString(">註冊</a>")))
                .andExpect(content().string(not(containsString("Wrong username or password."))));
        chinese("/login?emailConfirmed")
                .andExpect(content().string(containsString("您的電子郵件地址已確認，現在可以登入了。")));
        chinese("/login?passwordChanged")
                .andExpect(content().string(containsString("您的密碼已變更，請使用新密碼登入。")));
        chinese("/login?sessionEnded")
                .andExpect(content().string(containsString("系統已將您登出。")));
    }

    @Test
    void theLoginPageStaysEnglishByDefault() throws Exception {
        mockMvc.perform(get("/login?sessionEnded"))
                .andExpect(content().string(containsString("<title>Log in</title>")))
                .andExpect(content().string(containsString("You&#39;ve been logged out because your password was "
                        + "changed.")))
                .andExpect(content().string(containsString("No account yet?")));
    }

    @Test
    void theSignupPageIsInChinese() throws Exception {
        chinese("/signup")
                .andExpect(content().string(containsString("<title>註冊</title>")))
                .andExpect(content().string(containsString("<h1>註冊</h1>")))
                .andExpect(content().string(containsString("有了帳戶，就能在部落格文章下留言。")))
                .andExpect(content().string(containsString("<span>電子郵件</span>")))
                .andExpect(content().string(containsString("<span>再次輸入密碼</span>")))
                .andExpect(content().string(containsString("<span>與上方的密碼相同</span>")))
                .andExpect(content().string(containsString("已經有帳戶了嗎？")))
                .andExpect(content().string(not(containsString("Already have an account?"))))
                .andExpect(content().string(not(containsString("Password again"))));
    }

    @Test
    void theSignupPageStaysEnglishByDefault() throws Exception {
        mockMvc.perform(get("/signup"))
                .andExpect(content().string(containsString("<h1>Sign up</h1>")))
                .andExpect(content().string(containsString("We&#39;ll email you a link to confirm your address.")))
                .andExpect(content().string(containsString("<span>Same as the password above</span>")));
    }

    @Test
    void requirementChecklistsCarryTheirWordsForTheScript() throws Exception {
        chinese("/signup")
                .andExpect(content().string(containsString("data-met=\"（已符合）\"")))
                .andExpect(content().string(containsString("data-unmet=\"（尚未符合）\"")))
                .andExpect(content().string(containsString("data-invalid=\"請先符合此欄位下方列出的條件。\"")));
        mockMvc.perform(get("/signup"))
                .andExpect(content().string(containsString("data-met=\"(met)\"")))
                .andExpect(content().string(containsString("data-unmet=\"(not met yet)\"")));
    }

    // ---------- Messages with numbers and quote marks ----------

    @Test
    void waitingTimesAreSingularOrPluralInEnglishAndPlainInChinese() {
        Locale english = SupportedLocales.ENGLISH;
        Locale chinese = SupportedLocales.TRADITIONAL_CHINESE;

        assertThat(message(english, "login.tooMany", 1)).isEqualTo("Too many failed logins. Try again in 1 minute.");
        assertThat(message(english, "login.tooMany", 15)).isEqualTo("Too many failed logins. Try again in 15 minutes.");
        assertThat(message(english, "signup.tooMany", 60)).isEqualTo("Too many sign-ups. Try again in 60 minutes.");
        assertThat(message(chinese, "login.tooMany", 1)).isEqualTo("登入失敗次數過多，請於 1 分鐘後再試。");
        assertThat(message(chinese, "login.tooMany", 15)).isEqualTo("登入失敗次數過多，請於 15 分鐘後再試。");
        assertThat(message(chinese, "signup.tooMany", 60)).isEqualTo("註冊次數過多，請於 60 分鐘後再試。");
    }

    @Test
    void quoteMarksComeOutOnceWhetherOrNotAMessageHasArguments() {
        assertThat(message(SupportedLocales.ENGLISH, "login.sessionEnded"))
                .isEqualTo("You've been logged out because your password was changed.");
        assertThat(message(SupportedLocales.ENGLISH, "signup.intro")).contains("We'll email you");
        assertThat(message(SupportedLocales.ENGLISH, "nav.loggedInAs", "o'neil")).isEqualTo("Logged in as o'neil");
    }
}
