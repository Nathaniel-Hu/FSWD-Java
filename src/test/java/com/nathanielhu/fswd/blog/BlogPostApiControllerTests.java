package com.nathanielhu.fswd.blog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

// Full app with the real security rules; @Transactional undoes each test's changes
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BlogPostApiControllerTests {

    private static final String NEW_VALUES = """
            { "title": " New title ", "body": "First paragraph.\\n\\nSecond paragraph." }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BlogPostRepository repository;

    private BlogPost existing;

    @BeforeEach
    void startWithOnePost() {
        repository.deleteAll();
        existing = repository.save(new BlogPost("Original title", "Original body"));
    }

    private String existingUrl() {
        return "/api/posts/" + existing.getId();
    }

    // One request of each kind that changes data. Built fresh each time, since .with() modifies them.
    private List<MockHttpServletRequestBuilder> changes() {
        return List.of(
                post("/api/posts").contentType(MediaType.APPLICATION_JSON).content(NEW_VALUES),
                put(existingUrl()).contentType(MediaType.APPLICATION_JSON).content(NEW_VALUES),
                delete(existingUrl()));
    }

    private void assertNothingChanged() {
        assertThat(repository.findAll()).singleElement()
                .satisfies(post -> assertThat(post.getTitle()).isEqualTo("Original title"));
    }

    // ---------- Who can do what ----------

    @Test
    void anyoneCanRead() throws Exception {
        mockMvc.perform(get("/api/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get(existingUrl()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Original title"))
                .andExpect(jsonPath("$.body").value("Original body"))
                .andExpect(jsonPath("$.createdAt").isString());
    }

    @Test
    void visitorsCannotCreateEditOrDelete() throws Exception {
        for (var change : changes()) {
            mockMvc.perform(change.with(csrf().asHeader())).andExpect(status().isUnauthorized());
        }
        assertNothingChanged();
    }

    @Test
    void loggedInNonAdminsCannotCreateEditOrDelete() throws Exception {
        for (var change : changes()) {
            mockMvc.perform(change.with(user("someone").roles("USER")).with(csrf().asHeader()))
                    .andExpect(status().isForbidden());
        }
        assertNothingChanged();
    }

    @Test
    void adminSessionWithoutACsrfTokenCannotCreateEditOrDelete() throws Exception {
        for (var change : changes()) {
            mockMvc.perform(change.with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
        }
        assertNothingChanged();
    }

    // The Blog page's form: a login session plus the CSRF token
    @Test
    void adminSessionWithACsrfTokenCanCreateEditAndDelete() throws Exception {
        for (var change : changes()) {
            mockMvc.perform(change.with(user("admin").roles("ADMIN")).with(csrf().asHeader()))
                    .andExpect(status().is2xxSuccessful());
        }
    }

    // ---------- What each request does (as the admin, with Basic auth like curl) ----------

    @Test
    void creatingReturns201AndThePostCanBeFetched() throws Exception {
        String location = mockMvc.perform(post("/api/posts").with(httpBasic("test-admin", "test-password"))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_VALUES))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("http://localhost/api/posts/\\d+")))
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(get(location))
                .andExpect(jsonPath("$.title").value("New title"))
                .andExpect(jsonPath("$.body").value("First paragraph.\n\nSecond paragraph."));
    }

    @Test
    void editingReplacesThePost() throws Exception {
        mockMvc.perform(put(existingUrl()).with(httpBasic("test-admin", "test-password"))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_VALUES))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(existing.getId()))
                .andExpect(jsonPath("$.title").value("New title"));

        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void deletingReturns204AndThePostIsGone() throws Exception {
        mockMvc.perform(delete(existingUrl()).with(httpBasic("test-admin", "test-password")))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(existingUrl()))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidValuesReturn400WithFieldErrorsAndChangeNothing() throws Exception {
        String invalid = "{ \"title\": \"" + "x".repeat(BlogPost.TITLE_MAX + 1) + "\", \"body\": \" \" }";

        for (var request : List.of(post("/api/posts"), put(existingUrl()))) {
            mockMvc.perform(request.with(httpBasic("test-admin", "test-password"))
                            .contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.title").exists())
                    .andExpect(jsonPath("$.errors.body").exists());
        }
        assertNothingChanged();
    }

    @Test
    void unknownIdsReturn404() throws Exception {
        mockMvc.perform(get("/api/posts/999999")).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/posts/999999").with(httpBasic("test-admin", "test-password"))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_VALUES))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/posts/999999").with(httpBasic("test-admin", "test-password")))
                .andExpect(status().isNotFound());
    }
}
