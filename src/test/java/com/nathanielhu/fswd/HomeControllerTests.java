package com.nathanielhu.fswd;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

// Test values override profile.yml so this test doesn't depend on your real info.
@SpringBootTest(properties = {
        "profile.page-title=Test Title",
        "profile.greeting=Test Greeting",
        // "\\n" (not "\n"): these strings are parsed in .properties format, where a real newline ends the value
        "profile.about=First paragraph, with a comma,\\nwrapped onto two lines.\\n\\nSecond paragraph.\\n",
        "profile.contact.email=test@example.com",
        "profile.contact.links[0].label=GitHub",
        "profile.contact.links[0].url=https://github.com/test-user",
        "profile.contact.links[0].text=github.com/test-user"
})
@AutoConfigureMockMvc
class HomeControllerTests {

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
                .andExpect(content().string(containsString("href=\"mailto:test@example.com\"")))
                .andExpect(content().string(containsString("href=\"https://github.com/test-user\"")))
                .andExpect(content().string(containsString("GitHub:")))
                .andExpect(content().string(not(containsString("linkedin"))));
    }
}
