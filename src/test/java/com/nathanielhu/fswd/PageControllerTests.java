package com.nathanielhu.fswd;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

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
        "pages.resume.intro=Resume intro."
})
@AutoConfigureMockMvc
class PageControllerTests {

    @Autowired
    private MockMvc mockMvc;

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
            "/resume,   Resume"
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

    @ParameterizedTest
    @CsvSource({
            "/,         Test Title",
            "/projects, Projects Title",
            "/blog,     Blog Title",
            "/resume,   Resume Title"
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
