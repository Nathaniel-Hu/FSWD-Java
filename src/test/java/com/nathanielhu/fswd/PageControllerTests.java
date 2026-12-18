package com.nathanielhu.fswd;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.nathanielhu.fswd.blog.BlogPost;
import com.nathanielhu.fswd.blog.BlogPostRepository;
import com.nathanielhu.fswd.scripture.Scripture;
import com.nathanielhu.fswd.scripture.ScriptureRepository;

// Test values override profile.yml so these tests don't depend on your real info.
@SpringBootTest(properties = {
        "profile.page-title=Test Title",
        "profile.greeting=Test Greeting",
        // "\\n" (not "\n"): these strings are parsed in .properties format, where a real newline ends the value
        "profile.about=First paragraph, with a comma,\\nwrapped onto two lines.\\n\\nSecond paragraph.\\n",
        "profile.learn-more=Test learn more text.",
        "profile.contact.email=test@example.com",
        "profile.contact.links[0].label=GitHub",
        "profile.contact.links[0].icon=github",
        "profile.contact.links[0].url=https://github.com/test-user",
        "profile.contact.links[0].text=github.com/test-user",
        "pages.projects.page-title=Projects Title",
        "pages.projects.heading=Projects Heading",
        "pages.projects.intro=Projects intro, with a comma.\\n\\nSecond projects paragraph.",
        "pages.blog.page-title=Blog Title",
        "pages.blog.heading=Blog Heading",
        "pages.blog.intro=Blog intro.",
        "pages.resume.page-title=Resume Title",
        "pages.resume.heading=Resume Heading",
        "pages.resume.intro=Resume intro.",
        "pages.scripture.page-title=Scripture Title",
        "pages.scripture.heading=Scripture Heading",
        "pages.scripture.intro=Scripture intro.",
        "pages.discover.page-title=Discover Title",
        "pages.discover.heading=Discover Heading",
        "pages.discover.intro=Discover intro.",
        "pages.account.page-title=Account Title",
        "pages.account.heading=Account Heading",
        "pages.account.intro=Account intro."
})
@AutoConfigureMockMvc
@Transactional // Scriptures and posts saved by a test are removed afterwards
class PageControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ScriptureRepository scriptures;

    @Autowired
    private BlogPostRepository posts;

    @BeforeEach
    void startEmpty() {
        scriptures.deleteAll();
        posts.deleteAll();
    }

    @Test
    void homePageShowsProfileInfo() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<title>Test Title</title>")))
                .andExpect(content().string(containsString("Test Greeting")))
                .andExpect(content().string(containsString(
                        "<p>First paragraph, with a comma, wrapped onto two lines.</p>")))
                .andExpect(content().string(containsString("<p>Second paragraph.</p>")))
                .andExpect(content().string(containsString("<p>Test learn more text.</p>")))
                .andExpect(content().string(containsString("href=\"mailto:test@example.com\"")))
                .andExpect(content().string(containsString("href=\"https://github.com/test-user\"")))
                .andExpect(content().string(containsString("GitHub:")))
                .andExpect(content().string(containsString("--icon: url(/icons/email.svg)")))
                .andExpect(content().string(containsString("--icon: url(/icons/github.svg)")))
                .andExpect(content().string(not(containsString("linkedin"))));
    }

    @ParameterizedTest
    @CsvSource({
            "/projects, Projects",
            "/blog,     Blog",
            "/resume,   Resume",
            "/scripture, Scripture"
    })
    void simplePagesShowContentFromTheirYmlFile(String path, String name) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<title>" + name + " Title</title>")))
                .andExpect(content().string(containsString("<h1>" + name + " Heading</h1>")))
                .andExpect(content().string(containsString("<p>" + name + " intro")));
    }

    @Test
    void accountPageShowsContentFromItsYmlFileAndIsMarkedInTheNavBar() throws Exception {
        mockMvc.perform(get("/account").with(user("test-admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<title>Account Title</title>")))
                .andExpect(content().string(containsString("<h1>Account Heading</h1>")))
                .andExpect(content().string(containsString("<p>Account intro.</p>")))
                .andExpect(content().string(containsString(
                        "<a href=\"/account\" aria-current=\"page\">My Account</a>")))
                .andExpect(content().string(containsString("<dd>test-admin</dd>")));
    }

    @Test
    void discoverPageShowsContentFromItsYmlFileAndIsMarkedInTheNavBar() throws Exception {
        mockMvc.perform(get("/discover").with(user("test-admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<title>Discover Title</title>")))
                .andExpect(content().string(containsString("<h1>Discover Heading</h1>")))
                .andExpect(content().string(containsString("<p>Discover intro.</p>")))
                .andExpect(content().string(containsString(
                        "<a href=\"/discover\" aria-current=\"page\">Discover</a>")));
    }

    @Test
    void discoverTabsOpenTheirOwnPagesAndMarkTheOpenOne() throws Exception {
        var feed = "<a href=\"/discover\" aria-current=\"page\">Feed</a>";
        var followers = "<a href=\"/discover/followers\" aria-current=\"page\">Followers</a>";
        var following = "<a href=\"/discover/following\" aria-current=\"page\">Following</a>";
        var blocked = "<a href=\"/discover/blocked\" aria-current=\"page\">Blocked</a>";
        var tabs = Map.of("/discover", feed, "/discover/followers", followers,
                "/discover/following", following, "/discover/blocked", blocked);
        for (var tab : tabs.entrySet()) {
            var result = mockMvc.perform(get(tab.getKey()).with(user("test-admin").roles("ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("<h1>Discover Heading</h1>")))
                    .andExpect(content().string(containsString(tab.getValue())))
                    // The Discover link in the nav bar stays marked on every tab
                    .andExpect(content().string(containsString(
                            "<a href=\"/discover\" aria-current=\"page\">Discover</a>")));
            for (var other : tabs.values()) {
                if (!other.equals(tab.getValue())) {
                    result.andExpect(content().string(not(containsString(other))));
                }
            }
        }
    }

    @Test
    void onlyTheFeedTabShowsProfiles() throws Exception {
        mockMvc.perform(get("/discover").with(user("test-admin").roles("ADMIN")))
                .andExpect(content().string(containsString("<h2>My Profile</h2>")))
                .andExpect(content().string(containsString("<h2>Other People</h2>")));
        for (String path : new String[] { "/discover/followers", "/discover/following", "/discover/blocked" }) {
            mockMvc.perform(get(path).with(user("test-admin").roles("ADMIN")))
                    .andExpect(content().string(not(containsString("<h2>My Profile</h2>"))))
                    .andExpect(content().string(not(containsString("<h2>Other People</h2>"))));
        }
        mockMvc.perform(get("/discover/followers").with(user("test-admin").roles("ADMIN")))
                .andExpect(content().string(containsString("<h2>Followers</h2>")));
        mockMvc.perform(get("/discover/following").with(user("test-admin").roles("ADMIN")))
                .andExpect(content().string(containsString("<h2>Following</h2>")));
        mockMvc.perform(get("/discover/blocked").with(user("test-admin").roles("ADMIN")))
                .andExpect(content().string(containsString("<h2>Blocked</h2>")))
                .andExpect(content().string(containsString("The people you block will be shown here.")))
                .andExpect(content().string(not(containsString("class=\"profile-card\""))));
    }

    @Test
    void discoverTabsNeedALogin() throws Exception {
        for (String path : new String[] { "/discover/followers", "/discover/following", "/discover/blocked" }) {
            mockMvc.perform(get(path).accept(MediaType.TEXT_HTML)).andExpect(redirectedUrl("/login"));
        }
    }

    @Test
    void discoverPageNeedsALoginAndOpensAfterIt() throws Exception {
        // Accept: text/html like a browser, so a missing login redirects instead of returning 401
        var session = (MockHttpSession) mockMvc.perform(get("/discover").accept(MediaType.TEXT_HTML))
                .andExpect(redirectedUrl("/login"))
                .andReturn().getRequest().getSession(false);

        mockMvc.perform(post("/login").session(session).with(csrf())
                .param("username", "test-admin").param("password", "test-password"))
                .andExpect(authenticated())
                .andExpect(redirectedUrlPattern("**/discover*"));
    }

    @Test
    void loggingOutFromDiscoverGoesToAPublicPage() throws Exception {
        mockMvc.perform(post("/logout").with(user("someone").roles("USER")).with(csrf()).param("from", "/discover"))
                .andExpect(redirectedUrl("/scripture"));
    }

    @Test
    void discoverIsBetweenScriptureAndMyAccountInTheNavBar() throws Exception {
        mockMvc.perform(get("/").with(user("someone").roles("USER")))
                .andExpect(content().string(
                        stringContainsInOrder(">Scripture</a>", ">Discover</a>", ">My Account</a>")));
    }

    @Test
    void introTextIsSplitIntoParagraphs() throws Exception {
        mockMvc.perform(get("/projects"))
                .andExpect(content().string(containsString("<p>Projects intro, with a comma.</p>")))
                .andExpect(content().string(containsString("<p>Second projects paragraph.</p>")));
    }

    @Test
    void scripturePageShowsAScriptureFromTheDatabase() throws Exception {
        scriptures.save(new Scripture("Psalms", 23, 1, 2, "The Lord is my shepherd.", "KJV", "A comfort."));

        mockMvc.perform(get("/scripture"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The Lord is my shepherd.")))
                .andExpect(content().string(containsString("Psalms 23:1-2")))
                .andExpect(content().string(containsString(">KJV<")))
                .andExpect(content().string(containsString("A comfort.")))
                .andExpect(content().string(containsString("data-api=\"/api/scriptures/random\"")))
                .andExpect(content().string(containsString("<figure id=\"scripture\" class=\"scripture\" data-id")))
                .andExpect(content().string(containsString(
                        "<button id=\"scripture-next\" class=\"button\" type=\"button\">")))
                .andExpect(content().string(containsString(
                        "<p id=\"scripture-empty\" class=\"scripture-empty\" hidden")));
    }

    @Test
    void scripturePageShowsAMessageWhenThereAreNoScriptures() throws Exception {
        mockMvc.perform(get("/scripture"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<p id=\"scripture-empty\" class=\"scripture-empty\">")))
                // Still in the page, hidden, so a newly added scripture can be shown without reloading
                .andExpect(content().string(containsString("data-api=\"/api/scriptures/random\" hidden=\"hidden\">")))
                .andExpect(content().string(containsString(
                        "<button id=\"scripture-next\" class=\"button\" type=\"button\" hidden")));
    }

    @Test
    void visitorsDoNotSeeTheScriptureFormOrButtons() throws Exception {
        mockMvc.perform(get("/scripture"))
                .andExpect(content().string(not(containsString("id=\"scripture-form\""))))
                .andExpect(content().string(not(containsString("id=\"scripture-edit\""))))
                .andExpect(content().string(not(containsString("id=\"scripture-delete\""))));
    }

    @Test
    void adminSeesEditAndDeleteButtonsForTheShownScripture() throws Exception {
        scriptures.save(new Scripture("Psalms", 23, 1, null, "The Lord is my shepherd.", null, null));

        mockMvc.perform(get("/scripture").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString(
                        "<button id=\"scripture-edit\" class=\"button\" type=\"button\">Edit</button>")))
                .andExpect(content().string(containsString(
                        "<button id=\"scripture-delete\" class=\"button button-danger\" type=\"button\">"
                                + "Delete</button>")));
    }

    @Test
    void adminSeesTheAddFormWithACsrfToken() throws Exception {
        mockMvc.perform(get("/scripture").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("id=\"scripture-form\"")))
                .andExpect(content().string(containsString("data-api=\"/api/scriptures\"")))
                .andExpect(content().string(containsString("data-csrf-header=\"X-CSRF-TOKEN\"")))
                .andExpect(content().string(containsString("data-csrf-token=\"")));
    }

    // ---------- Blog page ----------

    @Test
    void blogPageShowsPostsNewestFirstWithTheirTextEscaped() throws Exception {
        posts.save(new BlogPost("Older post", "First line\nSecond line"));
        posts.save(new BlogPost("Newer post", "<script>alert(1)</script>"));

        mockMvc.perform(get("/blog"))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("Newer post", "Older post")))
                .andExpect(content().string(containsString("First line\nSecond line")))
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(1)"))))
                .andExpect(content().string(containsString("<p id=\"blog-empty\" class=\"blog-empty\" hidden")));
    }

    @Test
    void blogPageShowsAMessageWhenThereAreNoPosts() throws Exception {
        mockMvc.perform(get("/blog"))
                .andExpect(content().string(containsString("<p id=\"blog-empty\" class=\"blog-empty\">")));
    }

    @Test
    void onlyTheAdminSeesTheBlogFormAndButtons() throws Exception {
        posts.save(new BlogPost("A post", "Text"));

        mockMvc.perform(get("/blog").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("id=\"blog-form\"")))
                .andExpect(content().string(containsString("data-api=\"/api/posts\"")))
                .andExpect(content().string(containsString("data-csrf-token=\"")))
                .andExpect(content().string(containsString("data-action=\"edit\"")))
                .andExpect(content().string(containsString("data-action=\"delete\"")));

        for (var visitor : List.of(anonymous(), user("someone").roles("USER"))) {
            mockMvc.perform(get("/blog").with(visitor))
                    .andExpect(content().string(containsString("A post")))
                    .andExpect(content().string(not(containsString("id=\"blog-form\""))))
                    .andExpect(content().string(not(containsString("data-action="))))
                    .andExpect(content().string(not(containsString("src=\"/js/blog.js\""))));
        }
    }

    // ---------- Logging in and out ----------

    @ParameterizedTest
    @ValueSource(strings = { "/", "/projects", "/blog", "/resume", "/scripture" })
    void navBarShowsTheLoginStatusOnEveryPage(String path) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(content().string(containsString("href=\"/login?from=" + path + "\">Log in</a>")))
                .andExpect(content().string(not(containsString("nav-username"))))
                .andExpect(content().string(not(containsString("href=\"/discover\""))))
                .andExpect(content().string(not(containsString("href=\"/account\""))))
                .andExpect(content().string(not(containsString("action=\"/logout\""))));

        // Any logged-in user, not just the admin
        mockMvc.perform(get(path).with(user("some<one>").roles("USER")))
                .andExpect(content().string(containsString(">some&lt;one&gt;</span>")))
                .andExpect(content().string(containsString("<a href=\"/account\">My Account</a>")))
                .andExpect(content().string(containsString("action=\"/logout\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString(
                        "<input type=\"hidden\" name=\"from\" value=\"" + path + "\">")))
                .andExpect(content().string(not(containsString("href=\"/login"))));
    }

    @ParameterizedTest
    @ValueSource(strings = { "/", "/projects", "/blog", "/resume", "/scripture" })
    void loggingInAndOutGoesBackToThePageYouWereOn(String path) throws Exception {
        mockMvc.perform(login("test-password", path)).andExpect(redirectedUrl(path));
        mockMvc.perform(post("/logout").with(user("admin").roles("ADMIN")).with(csrf()).param("from", path))
                .andExpect(redirectedUrl(path));
    }

    @Test
    void loginPageNavBarHasNoLoginLink() throws Exception {
        mockMvc.perform(get("/login")).andExpect(content().string(not(containsString("href=\"/login"))));
    }

    @Test
    void loggingInAndOutFromTheBlogGoesBackToTheBlog() throws Exception {
        mockMvc.perform(get("/login").param("from", "/blog"))
                .andExpect(content().string(containsString("<input type=\"hidden\" name=\"from\" value=\"/blog\">")));

        mockMvc.perform(login("test-password", "/blog"))
                .andExpect(authenticated().withRoles("ADMIN"))
                .andExpect(redirectedUrl("/blog"));
        mockMvc.perform(login("wrong-password", "/blog"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error&from=/blog"));
        mockMvc.perform(post("/logout").with(user("admin").roles("ADMIN")).with(csrf()).param("from", "/blog"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/blog"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "https://evil.example", "//evil.example", "/blog/../other", "" })
    void loggingInAndOutNeverRedirectsToAnUnlistedPage(String from) throws Exception {
        mockMvc.perform(login("test-password", from)).andExpect(redirectedUrl("/scripture"));
        mockMvc.perform(login("wrong-password", from)).andExpect(redirectedUrl("/login?error"));
        mockMvc.perform(post("/logout").with(user("admin").roles("ADMIN")).with(csrf()).param("from", from))
                .andExpect(redirectedUrl("/scripture"));
    }

    private static RequestBuilder login(String password, String from) {
        return post("/login").with(csrf())
                .param("username", "test-admin").param("password", password).param("from", from);
    }

    @Test
    void loginPageHasAFormWithACsrfToken() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<h1>Log in</h1>")))
                .andExpect(content().string(containsString("action=\"/login\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(not(containsString("Wrong username or password."))));
    }

    @Test
    void loggingInGoesToTheScripturePage() throws Exception {
        mockMvc.perform(formLogin("/login").user("test-admin").password("test-password"))
                .andExpect(authenticated().withRoles("ADMIN"))
                .andExpect(redirectedUrl("/scripture"));
    }

    @Test
    void wrongLoginGoesBackToTheLoginPageWithAnError() throws Exception {
        mockMvc.perform(formLogin("/login").user("test-admin").password("wrong-password"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));

        mockMvc.perform(get("/login").param("error", ""))
                .andExpect(content().string(containsString("Wrong username or password.")));
    }

    @ParameterizedTest
    @CsvSource({
            "/,         Test Title",
            "/projects, Projects Title",
            "/blog,     Blog Title",
            "/resume,   Resume Title",
            "/scripture, Scripture Title"
    })
    void everyPageHasNavBarWithCurrentPageMarkedAndContactFooter(String path, String title) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<title>" + title + "</title>")))
                .andExpect(content().string(containsString("id=\"theme-toggle\"")))
                .andExpect(content().string(containsString("<a href=\"" + path + "\" aria-current=\"page\">")))
                .andExpect(content().string(containsString("href=\"mailto:test@example.com\"")));
    }
}
