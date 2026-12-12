package com.nathanielhu.fswd;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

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
        "pages.scripture.intro=Scripture intro."
})
@AutoConfigureMockMvc
@Transactional // Scriptures saved by a test are removed afterwards
class PageControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ScriptureRepository scriptures;

    @BeforeEach
    void startWithNoScriptures() {
        scriptures.deleteAll();
    }

    @Test
    void homePageShowsProfileInfo() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<title>Test Title</title>")))
                .andExpect(content().string(containsString("Test Greeting")))
                .andExpect(content().string(containsString("<p>First paragraph, with a comma, wrapped onto two lines.</p>")))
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
                .andExpect(content().string(containsString("<button id=\"scripture-next\" class=\"button\" type=\"button\">")))
                .andExpect(content().string(containsString("<p id=\"scripture-empty\" class=\"scripture-empty\" hidden")));
    }

    @Test
    void scripturePageShowsAMessageWhenThereAreNoScriptures() throws Exception {
        mockMvc.perform(get("/scripture"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<p id=\"scripture-empty\" class=\"scripture-empty\">")))
                // Still in the page, hidden, so a newly added scripture can be shown without reloading
                .andExpect(content().string(containsString("data-api=\"/api/scriptures/random\" hidden=\"hidden\">")))
                .andExpect(content().string(containsString("<button id=\"scripture-next\" class=\"button\" type=\"button\" hidden")));
    }

    @Test
    void visitorsSeeTheLoginLinkButNotTheAddForm() throws Exception {
        mockMvc.perform(get("/scripture"))
                .andExpect(content().string(containsString("href=\"/login\"")))
                .andExpect(content().string(not(containsString("id=\"scripture-form\""))))
                .andExpect(content().string(not(containsString("id=\"scripture-edit\""))))
                .andExpect(content().string(not(containsString("id=\"scripture-delete\""))))
                .andExpect(content().string(not(containsString("action=\"/logout\""))));
    }

    @Test
    void adminSeesEditAndDeleteButtonsForTheShownScripture() throws Exception {
        scriptures.save(new Scripture("Psalms", 23, 1, null, "The Lord is my shepherd.", null, null));

        mockMvc.perform(get("/scripture").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("<button id=\"scripture-edit\" class=\"button\" type=\"button\">Edit</button>")))
                .andExpect(content().string(containsString("<button id=\"scripture-delete\" class=\"button button-danger\" type=\"button\">Delete</button>")));
    }

    @Test
    void adminSeesTheAddFormWithACsrfToken() throws Exception {
        mockMvc.perform(get("/scripture").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("id=\"scripture-form\"")))
                .andExpect(content().string(containsString("data-api=\"/api/scriptures\"")))
                .andExpect(content().string(containsString("data-csrf-header=\"X-CSRF-TOKEN\"")))
                .andExpect(content().string(containsString("data-csrf-token=\"")))
                .andExpect(content().string(containsString("action=\"/logout\"")))
                .andExpect(content().string(not(containsString("href=\"/login\""))));
    }

    @Test
    void loginPageHasAFormWithACsrfToken() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<h1>Admin log in</h1>")))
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
