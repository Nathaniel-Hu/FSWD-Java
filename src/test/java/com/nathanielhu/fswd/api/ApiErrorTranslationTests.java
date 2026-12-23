package com.nathanielhu.fswd.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.nathanielhu.fswd.blog.BlogPost;
import com.nathanielhu.fswd.blog.BlogPostRepository;

/**
 * The mistakes the REST APIs report, in the language of the page that sent the request (its language cookie).
 * The field names in "errors" are the same in every language, since the pages' scripts look them up.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Posts created by a test are removed afterwards
class ApiErrorTranslationTests {

    private static final Cookie CHINESE = new Cookie("lang", "zh-TW");
    // A blank book, no chapter, a first verse below 1 and a translation that's too long
    private static final String BAD_SCRIPTURE = "{ \"book\": \" \", \"verseStart\": 0, \"verseEnd\": 5, "
            + "\"text\": \"x\", \"translation\": \"" + "x".repeat(21) + "\" }";
    private static final String BACKWARDS_VERSES = "{ \"book\": \"John\", \"chapter\": 3, \"verseStart\": 17, "
            + "\"verseEnd\": 16, \"text\": \"x\" }";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BlogPostRepository posts;

    private ResultActions send(MockHttpServletRequestBuilder request, String body, String username, String role)
            throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(user(username).roles(role)).with(csrf()))
                .andExpect(status().isBadRequest());
    }

    private ResultActions asAdmin(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request, body, "test-admin", "ADMIN");
    }

    // ---------- Scriptures ----------

    @Test
    void scriptureMistakesAreInChinese() throws Exception {
        asAdmin(post("/api/scriptures").cookie(CHINESE), BAD_SCRIPTURE)
                .andExpect(jsonPath("$.title").value("請求無效"))
                .andExpect(jsonPath("$.detail").value("部分欄位無效。"))
                .andExpect(jsonPath("$.errors.book").value("此欄位不得空白。"))
                .andExpect(jsonPath("$.errors.chapter").value("請輸入數字。"))
                .andExpect(jsonPath("$.errors.verseStart").value("必須是 1 以上的數字。"))
                .andExpect(jsonPath("$.errors.translation").value("最多只能使用 20 個字元。"));
        asAdmin(post("/api/scriptures").cookie(CHINESE), BACKWARDS_VERSES)
                .andExpect(jsonPath("$.errors.verseRangeValid").value("不得小於起始節數。"));
    }

    @Test
    void scriptureMistakesAreInEnglishByDefault() throws Exception {
        asAdmin(post("/api/scriptures"), BAD_SCRIPTURE)
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").value("Some fields are invalid."))
                .andExpect(jsonPath("$.errors.book").value("Must not be blank."))
                .andExpect(jsonPath("$.errors.chapter").value("Enter a number."))
                .andExpect(jsonPath("$.errors.verseStart").value("Must be 1 or more."))
                .andExpect(jsonPath("$.errors.translation").value("Use at most 20 characters."));
        asAdmin(put("/api/scriptures/1"), BACKWARDS_VERSES)
                .andExpect(jsonPath("$.errors.verseRangeValid").value("Must not be less than the first verse."));
    }

    // ---------- Blog posts and comments ----------

    @Test
    void blogPostMistakesAreInChinese() throws Exception {
        asAdmin(post("/api/posts").cookie(CHINESE), "{ \"title\": \"" + "x".repeat(151) + "\", \"body\": \"\" }")
                .andExpect(jsonPath("$.detail").value("部分欄位無效。"))
                .andExpect(jsonPath("$.errors.title").value("最多只能使用 150 個字元。"))
                .andExpect(jsonPath("$.errors.body").value("此欄位不得空白。"));
        asAdmin(put("/api/posts/1"), "{ \"title\": \"\", \"body\": \"Text\" }")
                .andExpect(jsonPath("$.errors.title").value("Must not be blank."));
    }

    @Test
    void commentMistakesAreInChinese() throws Exception {
        long id = posts.save(new BlogPost("Hello", "Text")).getId();
        String url = "/api/posts/" + id + "/comments";

        send(post(url).cookie(CHINESE), "{ \"text\": \" \" }", "alice", "USER")
                .andExpect(jsonPath("$.errors.text").value("此欄位不得空白。"));
        send(post(url).cookie(CHINESE), "{ \"text\": \"" + "x".repeat(2001) + "\" }", "alice", "USER")
                .andExpect(jsonPath("$.errors.text").value("最多只能使用 2000 個字元。"));
        send(post(url), "{ \"text\": \"\" }", "alice", "USER")
                .andExpect(jsonPath("$.errors.text").value("Must not be blank."));
    }
}
