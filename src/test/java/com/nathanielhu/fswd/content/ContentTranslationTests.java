package com.nathanielhu.fswd.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Locale;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.nathanielhu.fswd.i18n.SupportedLocales;
import com.nathanielhu.fswd.profile.ProfileProperties;

/** The content from the .yml files, in English or Traditional Chinese depending on the page's language. */
class ContentTranslationTests {

    private static final Locale ENGLISH = SupportedLocales.ENGLISH;
    private static final Locale CHINESE = SupportedLocales.TRADITIONAL_CHINESE;

    // ---------- Picking the language ----------

    @Test
    void aPageUsesItsChineseTextInChinese() {
        var page = new PageContent("Blog", "My Blog", "Intro.",
                new PageContent.Translation("部落格", "我的部落格", "簡介。"));

        assertThat(page.in(CHINESE)).isEqualTo(new PageContent("部落格", "我的部落格", "簡介。", null));
        assertThat(page.in(ENGLISH)).isSameAs(page);
        assertThat(page.in(Locale.FRENCH)).isSameAs(page);
    }

    @Test
    void chineseTextThatIsMissingOrBlankIsShownInEnglish() {
        var page = new PageContent("Blog", "My Blog", "Intro.", new PageContent.Translation(null, "  ", "簡介。"));
        assertThat(page.in(CHINESE)).isEqualTo(new PageContent("Blog", "My Blog", "簡介。", null));

        var untranslated = new PageContent("Blog", "My Blog", "Intro.", null);
        assertThat(untranslated.in(CHINESE)).isSameAs(untranslated);
    }

    @Test
    void theProfileUsesItsChineseTextInChineseAndKeepsItsContactDetails() {
        var contact = new ProfileProperties.Contact("me@example.com",
                List.of(new ProfileProperties.Link("GitHub", "github", "https://github.com/me", "github.com/me")));
        var profile = new ProfileProperties("Hello", "Hello!", "About.", "Learn more.", contact,
                new ProfileProperties.Translation("你好", "你好！", "關於。\n\n第二段。", ""));

        ProfileProperties chinese = profile.in(CHINESE);
        assertThat(chinese.pageTitle()).isEqualTo("你好");
        assertThat(chinese.greeting()).isEqualTo("你好！");
        assertThat(chinese.aboutParagraphs()).containsExactly("關於。", "第二段。");
        assertThat(chinese.learnMore()).isEqualTo("Learn more."); // Left empty, so it's in English
        assertThat(chinese.contact()).isEqualTo(contact);
        assertThat(profile.in(ENGLISH)).isSameAs(profile);
    }

    // ---------- The real .yml files ----------

    @Nested
    @SpringBootTest
    class TheContentFiles {

        @Autowired
        private PagesProperties pages;

        @Autowired
        private ProfileProperties profile;

        // A misspelled "zh-tw" would leave the Chinese out without an error
        @Test
        void everyPageAndTheProfileHaveAChineseSection() {
            for (PageContent page : List.of(pages.projects(), pages.blog(), pages.resume(), pages.scripture(),
                    pages.discover(), pages.account())) {
                assertThat(page.zhTw()).as(page.heading()).isNotNull();
            }
            assertThat(profile.zhTw()).isNotNull();
        }
    }

    // ---------- The pages ----------

    // Test values override the .yml files, so these tests don't depend on the real content
    @Nested
    @SpringBootTest(properties = {
            "profile.page-title=Test Title",
            "profile.greeting=Test Greeting",
            "profile.about=First paragraph.\\n\\nSecond paragraph.",
            "profile.learn-more=Test learn more text.",
            "profile.contact.email=test@example.com",
            "profile.zh-tw.page-title=測試標題",
            "profile.zh-tw.greeting=測試問候語",
            "profile.zh-tw.about=第一段。\\n\\n第二段。",
            "profile.zh-tw.learn-more=",
            "pages.blog.page-title=Blog Title",
            "pages.blog.heading=Blog Heading",
            "pages.blog.intro=Blog intro.",
            "pages.blog.zh-tw.page-title=部落格標題",
            "pages.blog.zh-tw.heading=部落格標題文字",
            "pages.blog.zh-tw.intro=部落格簡介。",
            "pages.resume.page-title=Resume Title",
            "pages.resume.heading=Resume Heading",
            "pages.resume.intro=Resume intro.",
            // Empty, so these are shown in English
            "pages.resume.zh-tw.page-title=",
            "pages.resume.zh-tw.heading=履歷標題文字",
            "pages.resume.zh-tw.intro=",
    })
    @AutoConfigureMockMvc
    class ThePages {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private PagesProperties pages;

        private ResultActions chinese(MockHttpServletRequestBuilder request) throws Exception {
            return mockMvc.perform(request.cookie(new Cookie("lang", "zh-TW"))).andExpect(status().isOk());
        }

        @Test
        void theHomePageIsInChinese() throws Exception {
            chinese(get("/"))
                    .andExpect(content().string(containsString("<title>測試標題</title>")))
                    .andExpect(content().string(containsString("<h1>測試問候語</h1>")))
                    .andExpect(content().string(containsString("<p>第一段。</p>")))
                    .andExpect(content().string(containsString("<p>第二段。</p>")))
                    // Its Chinese is left empty, so it's shown in English
                    .andExpect(content().string(containsString("Test learn more text.")))
                    // The contact details are the same in both languages
                    .andExpect(content().string(containsString(">test@example.com</a>")))
                    .andExpect(content().string(not(containsString("Test Greeting"))));
        }

        @Test
        void theHomePageStaysEnglishByDefault() throws Exception {
            mockMvc.perform(get("/"))
                    .andExpect(content().string(containsString("<title>Test Title</title>")))
                    .andExpect(content().string(containsString("<h1>Test Greeting</h1>")))
                    .andExpect(content().string(containsString("<p>First paragraph.</p>")))
                    .andExpect(content().string(not(containsString("測試"))));
        }

        @Test
        void aPageIsInChinese() throws Exception {
            chinese(get("/blog"))
                    .andExpect(content().string(containsString("<title>部落格標題</title>")))
                    .andExpect(content().string(containsString("<h1>部落格標題文字</h1>")))
                    .andExpect(content().string(containsString("<p>部落格簡介。</p>")))
                    .andExpect(content().string(not(containsString("Blog Heading"))));
            mockMvc.perform(get("/blog"))
                    .andExpect(content().string(containsString("<h1>Blog Heading</h1>")))
                    .andExpect(content().string(containsString("<p>Blog intro.</p>")));
        }

        @Test
        void aPageWithOnlySomeChineseShowsTheRestInEnglish() throws Exception {
            chinese(get("/resume"))
                    .andExpect(content().string(containsString("<title>Resume Title</title>")))
                    .andExpect(content().string(containsString("<h1>履歷標題文字</h1>")))
                    .andExpect(content().string(containsString("<p>Resume intro.</p>")));
        }

        @Test
        void theOtherPagesAreInChineseToo() throws Exception {
            // These come from the real .yml files, which the tests above don't override
            var admin = user("test-admin").roles("ADMIN");
            chinese(get("/projects")).andExpect(heading(pages.projects()));
            chinese(get("/scripture")).andExpect(heading(pages.scripture()));
            chinese(get("/discover").with(admin)).andExpect(heading(pages.discover()));
            chinese(get("/account").with(admin)).andExpect(heading(pages.account()));
        }

        private ResultMatcher heading(PageContent page) {
            return content().string(containsString("<h1>" + page.in(CHINESE).heading() + "</h1>"));
        }
    }
}
