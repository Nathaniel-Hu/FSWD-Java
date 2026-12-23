package com.nathanielhu.fswd;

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
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.nathanielhu.fswd.blog.BlogPost;
import com.nathanielhu.fswd.blog.BlogPostRepository;
import com.nathanielhu.fswd.comment.Comment;
import com.nathanielhu.fswd.comment.CommentRepository;
import com.nathanielhu.fswd.scripture.Scripture;
import com.nathanielhu.fswd.scripture.ScriptureRepository;
import com.nathanielhu.fswd.user.Role;
import com.nathanielhu.fswd.user.UserAccount;
import com.nathanielhu.fswd.user.UserAccountRepository;

/**
 * The Blog and Scripture pages in Traditional Chinese, including the words their scripts show. English is what
 * PageControllerTests checks; it's only checked here where a text could have changed by being translated. The
 * posts and scriptures aren't translated; the heading and intro of each page come from blog.yml and scripture.yml
 * (see ContentTranslationTests).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Posts, comments, scriptures and accounts created by a test are removed afterwards
class BlogScriptureTranslationTests {

    private static final Cookie CHINESE = new Cookie("lang", "zh-TW");
    // The words a script reads from its <script> tag, e.g. text.loginExpired (data-login-expired)
    private static final Pattern SCRIPT_TEXT = Pattern.compile("(?<![.\\w])text\\.([a-zA-Z]+)");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BlogPostRepository posts;

    @Autowired
    private CommentRepository comments;

    @Autowired
    private ScriptureRepository scriptures;

    @Autowired
    private UserAccountRepository accounts;

    private ResultActions chinese(String path, RequestPostProcessor visitor) throws Exception {
        return mockMvc.perform(get(path).cookie(CHINESE).with(visitor)).andExpect(status().isOk());
    }

    private ResultActions chinese(String path) throws Exception {
        return mockMvc.perform(get(path).cookie(CHINESE)).andExpect(status().isOk());
    }

    private static RequestPostProcessor admin() {
        return user("test-admin").roles("ADMIN");
    }

    private String page(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private BlogPost postWithAComment() {
        BlogPost post = posts.save(new BlogPost("Hello", "Text"));
        UserAccount alice = accounts.save(new UserAccount("alice", "{noop}unused", Role.USER));
        comments.saveAndFlush(new Comment(post, alice, "Nice post!"));
        return post;
    }

    // ---------- Blog ----------

    @Test
    void visitorsSeeTheBlogInChinese() throws Exception {
        chinese("/blog")
                .andExpect(content().string(containsString("目前還沒有任何文章。")));

        postWithAComment();
        String page = page(chinese("/blog")
                .andExpect(content().string(containsString("<h3>留言</h3>")))
                .andExpect(content().string(containsString("aria-label=\"「Hello」的留言\"")))
                // Nothing between the parts, since Chinese has no spaces between words
                .andExpect(content().string(containsString(">登入</a><span>或</span><a")))
                .andExpect(content().string(containsString(">註冊</a><span>後即可留言。</span></p>")))
                .andExpect(content().string(not(containsString("to comment.")))));
        // Dates are written the Chinese way, as js/comments.js does for new comments
        assertThat(page).containsPattern(">\\d{4}年\\d{1,2}月\\d{1,2}日</time>").doesNotContain("月 20");
    }

    @Test
    void theBlogStaysEnglishByDefault() throws Exception {
        postWithAComment();
        String page = page(mockMvc.perform(get("/blog"))
                .andExpect(content().string(containsString("<h3>Comments</h3>")))
                .andExpect(content().string(containsString("aria-label=\"Comments on Hello\"")))
                .andExpect(content().string(containsString(">Log in</a><span> or </span><a")))
                .andExpect(content().string(containsString(">sign up</a><span> to comment.</span></p>"))));
        assertThat(page).containsPattern(">\\d{1,2} [A-Z][a-z]+ \\d{4}</time>");
    }

    @Test
    void theCommentFormIsInChinese() throws Exception {
        postWithAComment();
        chinese("/blog", user("alice"))
                .andExpect(content().string(containsString("<span>新增留言</span>")))
                .andExpect(content().string(containsString(">送出留言</button>")))
                .andExpect(content().string(containsString("aria-label=\"刪除 alice 的留言\"")))
                .andExpect(content().string(containsString("aria-label=\"刪除您的留言\"")))
                .andExpect(content().string(containsString("data-empty=\"請先輸入內容。\"")))
                .andExpect(content().string(containsString("data-invalid=\"您的留言{0}。\"")))
                .andExpect(content().string(not(containsString(">Add comment<"))));
    }

    @Test
    void theAdminsBlogFormAndButtonsAreInChinese() throws Exception {
        posts.save(new BlogPost("Hello", "Text"));
        chinese("/blog", admin())
                .andExpect(content().string(containsString("<h2 id=\"blog-form-heading\">撰寫文章</h2>")))
                .andExpect(content().string(containsString("<span>標題</span>")))
                .andExpect(content().string(containsString("<span>內文</span>")))
                .andExpect(content().string(containsString(">發布文章</button>")))
                .andExpect(content().string(containsString(">取消編輯</button>")))
                .andExpect(content().string(containsString("aria-label=\"編輯「Hello」\">編輯</button>")))
                .andExpect(content().string(containsString("aria-label=\"刪除「Hello」\">刪除</button>")))
                .andExpect(content().string(containsString("data-edit-heading=\"編輯「{0}」\"")))
                .andExpect(content().string(containsString("data-delete-confirm=\"要刪除「{0}」及其所有留言嗎？此動作無法復原。\"")))
                .andExpect(content().string(not(containsString(">Publish post<"))));
    }

    @Test
    void scriptMessagesKeepTheirPlaceholderAndQuoteMarkForTheScript() throws Exception {
        mockMvc.perform(get("/blog").with(admin()))
                .andExpect(content().string(containsString(
                        "data-delete-confirm=\"Delete “{0}” and its comments? This can&#39;t be undone.\"")))
                .andExpect(content().string(containsString("data-deleted=\"Deleted “{0}”.\"")));
        mockMvc.perform(get("/scripture").with(admin()))
                .andExpect(content().string(containsString(
                        "data-delete-confirm=\"Delete {0}? This can&#39;t be undone.\"")))
                .andExpect(content().string(containsString(
                        "data-gone-while-editing=\"That scripture was deleted, so the changes "
                                + "couldn&#39;t be saved.\"")));
    }

    // ---------- Scripture ----------

    @Test
    void theScripturePageIsInChinese() throws Exception {
        chinese("/scripture")
                .andExpect(content().string(containsString("目前還沒有新增任何經文。")))
                .andExpect(content().string(containsString("data-load-failed=\"無法載入其他經文，請再試一次。\"")));

        scriptures.save(new Scripture("John", 3, 16, null, "For God so loved the world.", null, null));
        chinese("/scripture")
                .andExpect(content().string(containsString(">換一節</button>")))
                .andExpect(content().string(not(containsString(">Show another<"))));
    }

    @Test
    void theAdminsScriptureFormAndButtonsAreInChinese() throws Exception {
        scriptures.save(new Scripture("John", 3, 16, null, "For God so loved the world.", null, null));
        chinese("/scripture", admin())
                .andExpect(content().string(containsString(">編輯</button>")))
                .andExpect(content().string(containsString(">刪除</button>")))
                .andExpect(content().string(containsString("<h2 id=\"scripture-form-heading\">新增經文</h2>")))
                .andExpect(content().string(containsString("<span>書卷</span>")))
                .andExpect(content().string(containsString("placeholder=\"約翰福音\"")))
                .andExpect(content().string(containsString("<span>章</span>")))
                .andExpect(content().string(containsString("<span>節</span>")))
                .andExpect(content().string(containsString("<span>到第幾節</span>")))
                .andExpect(content().string(containsString("<span class=\"optional\">（選填）</span>")))
                .andExpect(content().string(containsString("<span>經文內容</span>")))
                .andExpect(content().string(containsString("<span>譯本</span>")))
                .andExpect(content().string(containsString("placeholder=\"和合本\"")))
                .andExpect(content().string(containsString("<span>附註</span>")))
                .andExpect(content().string(containsString("（選填，顯示在經文下方）")))
                .andExpect(content().string(containsString(">新增經文</button>")))
                .andExpect(content().string(containsString("data-saved=\"已儲存 {0} 的變更。\"")))
                .andExpect(content().string(not(containsString(">Add scripture<"))))
                .andExpect(content().string(not(containsString("(optional)"))));
    }

    // ---------- Every word a script reads is on its page ----------

    @Test
    void everyWordTheScriptsReadIsOnTheirScriptTag() throws Exception {
        postWithAComment();
        // Logged in as the admin, the pages have every script and all of their words
        String blog = page(chinese("/blog", admin()));
        String scripture = page(chinese("/scripture", admin()));

        assertHasWordsFor("comments.js", blog);
        assertHasWordsFor("blog.js", blog);
        assertHasWordsFor("scripture.js", scripture);
    }

    private void assertHasWordsFor(String script, String page) throws IOException {
        String code = Files.readString(Path.of("src/main/resources/static/js", script), StandardCharsets.UTF_8);
        Set<String> names = new TreeSet<>();
        SCRIPT_TEXT.matcher(code).results().forEach(match -> names.add(match.group(1)));
        assertThat(names).as(script).isNotEmpty();

        // The <script> tag of this script, up to the end of its attributes
        int start = page.indexOf("src=\"/js/" + script + "\"");
        assertThat(start).as(script).isNotNegative();
        String tag = page.substring(start, page.indexOf('>', start));
        for (String name : names) {
            // text.loginExpired is read from data-login-expired
            String attribute = "data-" + name.replaceAll("([A-Z])", "-$1").toLowerCase() + "=\"";
            assertThat(tag).as("%s needs %s", script, attribute).contains(attribute);
            assertThat(tag).as("%s has %s empty", script, attribute).doesNotContain(attribute + "\"");
        }
    }
}
