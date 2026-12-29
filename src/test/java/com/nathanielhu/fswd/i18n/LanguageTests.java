package com.nathanielhu.fswd.i18n;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.nathanielhu.fswd.user.Role;
import com.nathanielhu.fswd.user.UserAccount;
import com.nathanielhu.fswd.user.UserAccountRepository;

/** The language button in the nav bar, the cookie that remembers the choice, and the message files. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // The account created for a test is removed afterwards
class LanguageTests {

    private static final String ENGLISH_PAGE = "<html lang=\"en\"";
    private static final String CHINESE_PAGE = "<html lang=\"zh-TW\"";
    // The button when the page is in English: it names the language it switches to, and sends that language
    private static final String TO_CHINESE = "name=\"lang\" value=\"zh-TW\"";
    private static final String TO_ENGLISH = "name=\"lang\" value=\"en\"";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    @BeforeEach
    void createUser() {
        // The Discover and My Account pages show the logged-in user's own account
        repository.saveAndFlush(new UserAccount("alice", "{noop}unused", Role.USER));
    }

    private ResultActions switchTo(String lang, String from) throws Exception {
        var request = post("/language").with(csrf()).param("lang", lang);
        return mockMvc.perform(from == null ? request : request.param("from", from));
    }

    private ResultActions pageWithCookie(String path, String cookieValue) throws Exception {
        return mockMvc.perform(get(path).cookie(new Cookie("lang", cookieValue)));
    }

    // ---------- Which language a page is in ----------

    @Test
    void pagesAreInEnglishWithoutAChoiceEvenIfTheBrowserPrefersChinese() throws Exception {
        mockMvc.perform(get("/").header("Accept-Language", "zh-TW,zh;q=0.9"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(ENGLISH_PAGE)))
                .andExpect(content().string(containsString(TO_CHINESE)))
                .andExpect(content().string(containsString("title=\"Switch language\"")))
                .andExpect(content().string(containsString("繁體中文</button>")));
    }

    @Test
    void theChineseCookieMakesPagesTraditionalChinese() throws Exception {
        pageWithCookie("/", "zh-TW")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(CHINESE_PAGE)))
                .andExpect(content().string(containsString(TO_ENGLISH)))
                .andExpect(content().string(containsString("title=\"切換語言\"")))
                .andExpect(content().string(containsString("English</button>")))
                .andExpect(content().string(not(containsString("Switch language"))));
    }

    @Test
    void theButtonHasTheLanguageOfItsOwnName() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(content().string(matchesPattern("(?s).*<button [^>]*lang=\"zh-TW\"[^>]*>繁體中文.*")));
        pageWithCookie("/", "zh-TW")
                .andExpect(content().string(matchesPattern("(?s).*<button [^>]*lang=\"en\"[^>]*>English.*")));
    }

    @ParameterizedTest
    @ValueSource(strings = { "fr", "zh-CN", "xx", "", "<script>", "en" })
    void aCookieWithAnythingButASupportedLanguageIsEnglish(String value) throws Exception {
        pageWithCookie("/", value)
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(ENGLISH_PAGE)))
                .andExpect(content().string(containsString("Switch language")));
    }

    @Test
    void everyPageGetsTheLanguageAttribute() throws Exception {
        for (String path : new String[] { "/", "/projects", "/blog", "/resume", "/scripture", "/login", "/signup",
                "/forgot-password" }) {
            pageWithCookie(path, "zh-TW")
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(CHINESE_PAGE)));
        }
        mockMvc.perform(get("/discover").with(user("alice")).cookie(new Cookie("lang", "zh-TW")))
                .andExpect(content().string(containsString(CHINESE_PAGE)));
        mockMvc.perform(get("/account").with(user("alice")).cookie(new Cookie("lang", "zh-TW")))
                .andExpect(content().string(containsString(CHINESE_PAGE)));
    }

    // ---------- The button ----------

    @Test
    void theButtonSwitchesToChineseRemembersItAndGoesBackToThePage() throws Exception {
        switchTo("zh-TW", "/blog")
                .andExpect(redirectedUrl("/blog"))
                .andExpect(cookie().value("lang", "zh-TW"))
                .andExpect(cookie().path("lang", "/"))
                .andExpect(cookie().maxAge("lang", 365 * 24 * 60 * 60))
                .andExpect(cookie().sameSite("lang", "Lax"));
    }

    @Test
    void theButtonSwitchesBackToEnglish() throws Exception {
        switchTo("en", "/projects")
                .andExpect(redirectedUrl("/projects"))
                .andExpect(cookie().value("lang", "en"));
    }

    @Test
    void theQueryOfThePageIsKept() throws Exception {
        switchTo("zh-TW", "/discover/following?q=al").andExpect(redirectedUrl("/discover/following?q=al"));
    }

    @Test
    void theButtonComesBackToTheCurrentPageWithItsQuery() throws Exception {
        mockMvc.perform(get("/discover/followers?q=al").with(user("alice")))
                .andExpect(content().string(containsString("name=\"from\" value=\"/discover/followers?q=al\"")));
        mockMvc.perform(get("/blog"))
                .andExpect(content().string(containsString("name=\"from\" value=\"/blog\"")));
        mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("name=\"from\" value=\"/\"")));
    }

    @Test
    void aPageThatAnswersAFormComesBackToItsOwnAddressInsteadOfThePost() throws Exception {
        // A sign-up with mistakes is shown by POST /signup, which can't be opened again as a link
        mockMvc.perform(post("/signup").with(csrf()).param("username", "!").param("email", "no")
                        .param("password", "x").param("confirmPassword", "y"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("name=\"from\" value=\"/signup?"))))
                .andExpect(content().string(containsString("name=\"from\" value=\"/signup\"")));
    }

    @ParameterizedTest
    @ValueSource(strings = { "https://evil.example/", "//evil.example", "/\\evil.example", "/ /x", "/a{b}",
            "javascript:alert(1)", "evil", "", "/a\r\nSet-Cookie: x=y" })
    void anyAddressButOneOnThisSiteGoesToTheHomePage(String from) throws Exception {
        switchTo("zh-TW", from).andExpect(redirectedUrl("/"));
    }

    @Test
    void withoutAPageItGoesToTheHomePage() throws Exception {
        switchTo("zh-TW", null).andExpect(redirectedUrl("/")).andExpect(cookie().value("lang", "zh-TW"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "fr", "zh-CN", "zh", "xx", "", "<script>" })
    void aLanguageTheSiteDoesNotHaveChangesNothing(String lang) throws Exception {
        switchTo(lang, "/blog")
                .andExpect(redirectedUrl("/blog"))
                .andExpect(cookie().doesNotExist("lang"));
    }

    @Test
    void thePostNeedsACsrfToken() throws Exception {
        mockMvc.perform(post("/language").param("lang", "zh-TW").param("from", "/blog"))
                .andExpect(status().isForbidden())
                .andExpect(cookie().doesNotExist("lang"));
    }

    @Test
    void theButtonCarriesTheCsrfTokenAndWorksLoggedIn() throws Exception {
        mockMvc.perform(get("/").with(user("alice")))
                .andExpect(content().string(containsString("action=\"/language\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
        mockMvc.perform(post("/language").with(user("alice")).with(csrf()).param("lang", "zh-TW")
                        .param("from", "/account"))
                .andExpect(redirectedUrl("/account"))
                .andExpect(cookie().value("lang", "zh-TW"));
    }

    // ---------- The message files ----------

    private static Properties load(String file) throws IOException {
        var properties = new Properties();
        try (InputStream in = new ClassPathResource(file).getInputStream();
                var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }

    @Test
    void bothLanguagesHaveTheSameMessageKeysAndNoneIsEmpty() throws IOException {
        Properties english = load("messages.properties");
        Properties chinese = load("messages_zh_TW.properties");

        assertThat(chinese.stringPropertyNames()).isEqualTo(english.stringPropertyNames());
        assertThat(english.stringPropertyNames()).isNotEmpty();
        for (Properties messages : new Properties[] { english, chinese }) {
            messages.forEach((key, value) -> assertThat(value.toString()).as(key.toString()).isNotBlank());
        }
    }

    // Names that are the same in every language. Anything else that's identical was probably left untranslated.
    private static final Set<String> SAME_IN_BOTH = Set.of("profile.linkedin", "profile.github");

    @Test
    void theChineseMessagesAreNotJustTheEnglishOnes() throws IOException {
        Properties english = load("messages.properties");
        Properties chinese = load("messages_zh_TW.properties");

        Set<String> untranslated = english.stringPropertyNames().stream()
                .filter(key -> english.getProperty(key).equals(chinese.getProperty(key)))
                .collect(Collectors.toCollection(TreeSet::new));
        assertThat(untranslated).isEqualTo(new TreeSet<>(SAME_IN_BOTH));
    }

    @Test
    void supportedLanguagesAreFoundByTheirTags() {
        assertThat(SupportedLocales.find("zh-TW")).isEqualTo(SupportedLocales.TRADITIONAL_CHINESE);
        assertThat(SupportedLocales.find("zh_TW")).isEqualTo(SupportedLocales.TRADITIONAL_CHINESE);
        assertThat(SupportedLocales.find(" en ")).isEqualTo(SupportedLocales.ENGLISH);
        assertThat(SupportedLocales.find("fr")).isNull();
        assertThat(SupportedLocales.find(null)).isNull();
        assertThat(SupportedLocales.of("fr")).isEqualTo(SupportedLocales.ENGLISH);
    }
}
