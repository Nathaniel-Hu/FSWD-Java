package com.nathanielhu.fswd.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.nathanielhu.fswd.blog.BlogPost;
import com.nathanielhu.fswd.blog.BlogPostRepository;
import com.nathanielhu.fswd.user.Role;
import com.nathanielhu.fswd.user.UserAccount;
import com.nathanielhu.fswd.user.UserAccountRepository;

// Full app with the real security rules; @Transactional undoes each test's changes.
// Alice and Bob are regular users in the database; the admin comes from the test properties.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CommentApiControllerTests {

    private static final RequestPostProcessor ALICE = httpBasic("alice", "alice-password");
    private static final RequestPostProcessor BOB = httpBasic("bob", "bob-password");
    private static final RequestPostProcessor ADMIN = httpBasic("test-admin", "test-password");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BlogPostRepository posts;

    @Autowired
    private CommentRepository comments;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EntityManager entityManager;

    private BlogPost post;
    private String url;

    @BeforeEach
    void startWithOnePostAndTwoUsers() {
        posts.deleteAll();
        post = posts.save(new BlogPost("A post", "Text"));
        url = "/api/posts/" + post.getId() + "/comments";
        users.save(new UserAccount("alice", passwordEncoder.encode("alice-password"), Role.USER));
        users.save(new UserAccount("bob", passwordEncoder.encode("bob-password"), Role.USER));
    }

    private Comment saveComment(String username, String text) {
        return comments.saveAndFlush(new Comment(post, users.findByUsername(username).orElseThrow(), text));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    // ---------- Adding and reading ----------

    @Test
    void usersCanCommentAsThemselvesAndAnyoneCanRead() throws Exception {
        // The "author" in the body must be ignored
        mockMvc.perform(json(post(url), "{ \"text\": \" Nice! \", \"author\": \"bob\" }").with(ALICE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.author").value("alice"))
                .andExpect(jsonPath("$.text").value("Nice!"));
        mockMvc.perform(json(post(url), "{ \"text\": \"Thanks\" }").with(ADMIN)).andExpect(status().isCreated());

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].author").value("alice"))
                .andExpect(jsonPath("$[1].author").value("test-admin"))
                .andExpect(content().string(not(containsString("bcrypt"))));
    }

    @Test
    void commentingNeedsALoginAndASessionNeedsACsrfToken() throws Exception {
        String body = "{ \"text\": \"Hi\" }";
        mockMvc.perform(json(post(url), body).with(csrf().asHeader())).andExpect(status().isUnauthorized());
        mockMvc.perform(json(post(url), body).with(user("alice"))).andExpect(status().isForbidden());
        assertThat(comments.count()).isZero();

        mockMvc.perform(json(post(url), body).with(user("alice")).with(csrf().asHeader()))
                .andExpect(status().isCreated());
    }

    @Test
    void invalidCommentsAndUnknownPostsAreRefused() throws Exception {
        mockMvc.perform(json(post(url), "{ \"text\": \" \" }").with(ALICE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.text").exists());
        mockMvc.perform(json(post("/api/posts/999999/comments"), "{ \"text\": \"Hi\" }").with(ALICE))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/posts/999999/comments")).andExpect(status().isNotFound());
    }

    // ---------- Deleting ----------

    @Test
    void onlyTheAuthorOrTheAdminCanDeleteAComment() throws Exception {
        String first = url + "/" + saveComment("alice", "First").getId();
        String second = url + "/" + saveComment("alice", "Second").getId();

        mockMvc.perform(delete(first).with(csrf().asHeader())).andExpect(status().isUnauthorized());
        mockMvc.perform(delete(first).with(BOB)).andExpect(status().isForbidden());
        assertThat(comments.count()).isEqualTo(2);

        mockMvc.perform(delete(first).with(ALICE)).andExpect(status().isNoContent());
        mockMvc.perform(delete(second).with(ADMIN)).andExpect(status().isNoContent());
        mockMvc.perform(delete(second).with(ADMIN)).andExpect(status().isNotFound());
        assertThat(comments.count()).isZero();
    }

    @Test
    void deletingAPostDeletesItsComments() throws Exception {
        saveComment("alice", "Hi");
        entityManager.clear(); // Like a real request, which starts with nothing loaded

        mockMvc.perform(delete("/api/posts/" + post.getId()).with(ADMIN)).andExpect(status().isNoContent());
        entityManager.flush();

        assertThat(comments.count()).isZero();
    }

    // ---------- Regular users still can't change posts or scriptures ----------

    @Test
    void regularUsersCannotChangePostsOrScriptures() throws Exception {
        String body = "{ \"title\": \"Hacked\", \"body\": \"Hacked\" }";
        String postUrl = "/api/posts/" + post.getId();
        mockMvc.perform(json(post("/api/posts"), body).with(ALICE)).andExpect(status().isForbidden());
        mockMvc.perform(json(put(postUrl), body).with(ALICE)).andExpect(status().isForbidden());
        mockMvc.perform(delete(postUrl).with(ALICE)).andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/scriptures"), "{}").with(ALICE)).andExpect(status().isForbidden());

        assertThat(posts.findAll()).singleElement()
                .satisfies(saved -> assertThat(saved.getTitle()).isEqualTo("A post"));
    }

    // ---------- The Blog page ----------

    @Test
    void blogPageShowsCommentsEscapedAndTheControlsEachUserMayUse() throws Exception {
        saveComment("alice", "<img src=x onerror=alert(1)>");
        saveComment("bob", "Second");
        String aliceDelete = "aria-label=\"Delete comment by alice\"";
        String bobDelete = "aria-label=\"Delete comment by bob\"";

        mockMvc.perform(get("/blog"))
                .andExpect(content().string(stringContainsInOrder("&lt;img src=x", "Second")))
                .andExpect(content().string(not(containsString("<img src=x"))))
                .andExpect(content().string(containsString("href=\"/signup?from=/blog\"")))
                .andExpect(content().string(not(containsString("class=\"comment-form\""))))
                .andExpect(content().string(not(containsString("comment-delete"))));

        mockMvc.perform(get("/blog").with(user("alice").roles("USER")))
                .andExpect(content().string(containsString("class=\"comment-form\"")))
                .andExpect(content().string(containsString(aliceDelete)))
                .andExpect(content().string(not(containsString(bobDelete))))
                .andExpect(content().string(not(containsString("id=\"blog-form\""))));

        mockMvc.perform(get("/blog").with(user("test-admin").roles("ADMIN")))
                .andExpect(content().string(containsString(aliceDelete)))
                .andExpect(content().string(containsString(bobDelete)));
    }
}
