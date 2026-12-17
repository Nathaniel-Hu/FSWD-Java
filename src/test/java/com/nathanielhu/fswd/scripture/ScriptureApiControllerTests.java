package com.nathanielhu.fswd.scripture;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// Full app with the real security rules. The Basic-auth admin login comes from
// src/test/resources/config/application.properties. @Transactional undoes each test's changes.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ScriptureApiControllerTests {

    private static final String JOHN_3_16 = """
            {
                "book": "John",
                "chapter": 3,
                "verseStart": 16,
                "verseEnd": 17,
                "text": "For God so loved the world...",
                "translation": "KJV"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ScriptureRepository repository;

    @BeforeEach
    void startEmpty() {
        repository.deleteAll();
    }

    @Test
    void randomReturns404WhenThereAreNoScriptures() throws Exception {
        mockMvc.perform(get("/api/scriptures/random"))
                .andExpect(status().isNotFound());
    }

    @Test
    void randomReturnsAScriptureWithoutLoggingIn() throws Exception {
        repository.save(new Scripture("Psalms", 23, 1, null, "The Lord is my shepherd.", "KJV", "A comfort."));

        mockMvc.perform(get("/api/scriptures/random"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").value("Psalms 23:1"))
                .andExpect(jsonPath("$.text").value("The Lord is my shepherd."))
                .andExpect(jsonPath("$.translation").value("KJV"))
                .andExpect(jsonPath("$.note").value("A comfort."));
    }

    @Test
    void addingRequiresLogin() throws Exception {
        // No login and no CSRF token: the CSRF check rejects it first
        mockMvc.perform(post("/api/scriptures").contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/scriptures").with(httpBasic("test-admin", "wrong-password"))
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void notLoggedInGetsAPlain401SoBrowsersDontShowTheirOwnLoginBox() throws Exception {
        mockMvc.perform(post("/api/scriptures").with(csrf().asHeader())
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"));
    }

    // The Scripture page's form: logged in through /login (a session), sends the CSRF token
    @Test
    void loggedInAdminCanAddWithACsrfToken() throws Exception {
        mockMvc.perform(post("/api/scriptures").with(user("admin").roles("ADMIN")).with(csrf().asHeader())
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value("John 3:16-17"));
    }

    @Test
    void loggedInAdminWithoutACsrfTokenIsRejected() throws Exception {
        mockMvc.perform(post("/api/scriptures").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16))
                .andExpect(status().isForbidden());
    }

    @Test
    void loggedInNonAdminIsRejected() throws Exception {
        mockMvc.perform(post("/api/scriptures").with(user("someone").roles("USER")).with(csrf().asHeader())
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16))
                .andExpect(status().isForbidden());
    }

    // Scripts and curl: Basic auth on each request, no CSRF token needed
    @Test
    void addingReturns201AndTheNewScriptureCanBeFetched() throws Exception {
        String location = mockMvc.perform(post("/api/scriptures").with(httpBasic("test-admin", "test-password"))
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("http://localhost/api/scriptures/\\d+")))
                .andExpect(jsonPath("$.reference").value("John 3:16-17"))
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("For God so loved the world..."));

        mockMvc.perform(get("/api/scriptures"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void addingInvalidScriptureReturns400WithFieldErrors() throws Exception {
        String invalid = """
                { "book": " ", "chapter": 0, "verseStart": 5, "verseEnd": 2 }
                """;

        mockMvc.perform(post("/api/scriptures").with(httpBasic("test-admin", "test-password"))
                        .contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.book").exists())
                .andExpect(jsonPath("$.errors.chapter").exists())
                .andExpect(jsonPath("$.errors.text").exists())
                .andExpect(jsonPath("$.errors.verseRangeValid").value("verseEnd must not be less than verseStart"));
    }

    // ---------- Editing (PUT) ----------

    private static final String JOHN_3_16_EDITED = """
            {
                "book": "John",
                "chapter": 3,
                "verseStart": 16,
                "text": "For God so loved the world, that he gave his only begotten Son...",
                "translation": "KJV",
                "note": "Edited"
            }
            """;

    @Test
    void editingReplacesTheScripture() throws Exception {
        Scripture saved = repository.save(new Scripture("Jon", 3, 16, 17, "Typo", "KJV", null));

        mockMvc.perform(put("/api/scriptures/" + saved.getId()).with(httpBasic("test-admin", "test-password"))
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16_EDITED))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saved.getId()))
                .andExpect(jsonPath("$.reference").value("John 3:16"))
                .andExpect(jsonPath("$.note").value("Edited"));

        mockMvc.perform(get("/api/scriptures/" + saved.getId()))
                .andExpect(jsonPath("$.text")
                        .value("For God so loved the world, that he gave his only begotten Son..."))
                .andExpect(jsonPath("$.verseEnd").doesNotExist());
    }

    @Test
    void editingAnUnknownIdReturns404() throws Exception {
        mockMvc.perform(put("/api/scriptures/999999").with(httpBasic("test-admin", "test-password"))
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16_EDITED))
                .andExpect(status().isNotFound());
    }

    @Test
    void editingWithInvalidValuesReturns400AndChangesNothing() throws Exception {
        Scripture saved = repository.save(new Scripture("John", 3, 16, null, "Original", null, null));

        mockMvc.perform(put("/api/scriptures/" + saved.getId()).with(httpBasic("test-admin", "test-password"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"book\": \"John\", \"chapter\": 3, \"verseStart\": 16 }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.text").exists());

        mockMvc.perform(get("/api/scriptures/" + saved.getId()))
                .andExpect(jsonPath("$.text").value("Original"));
    }

    @Test
    void loggedInAdminCanEditWithACsrfTokenButNotWithout() throws Exception {
        Scripture saved = repository.save(new Scripture("John", 3, 16, null, "Original", null, null));

        mockMvc.perform(put("/api/scriptures/" + saved.getId()).with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16_EDITED))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/scriptures/" + saved.getId())
                        .with(user("admin").roles("ADMIN")).with(csrf().asHeader())
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16_EDITED))
                .andExpect(status().isOk());
    }

    @Test
    void editingRequiresLogin() throws Exception {
        Scripture saved = repository.save(new Scripture("John", 3, 16, null, "Original", null, null));

        mockMvc.perform(put("/api/scriptures/" + saved.getId()).with(csrf().asHeader())
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16_EDITED))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/scriptures/" + saved.getId())
                        .with(user("someone").roles("USER")).with(csrf().asHeader())
                        .contentType(MediaType.APPLICATION_JSON).content(JOHN_3_16_EDITED))
                .andExpect(status().isForbidden());
    }

    // ---------- Deleting ----------

    @Test
    void deletingReturns204AndTheScriptureIsGone() throws Exception {
        Scripture saved = repository.save(new Scripture("John", 3, 16, null, "Text", null, null));

        mockMvc.perform(delete("/api/scriptures/" + saved.getId()).with(httpBasic("test-admin", "test-password")))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/scriptures/" + saved.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/scriptures/random"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingAnUnknownIdReturns404() throws Exception {
        mockMvc.perform(delete("/api/scriptures/999999").with(httpBasic("test-admin", "test-password")))
                .andExpect(status().isNotFound());
    }

    @Test
    void loggedInAdminCanDeleteWithACsrfTokenButNotWithout() throws Exception {
        Scripture saved = repository.save(new Scripture("John", 3, 16, null, "Text", null, null));

        mockMvc.perform(delete("/api/scriptures/" + saved.getId()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/scriptures/" + saved.getId())
                        .with(user("admin").roles("ADMIN")).with(csrf().asHeader()))
                .andExpect(status().isNoContent());
    }

    @Test
    void deletingRequiresLogin() throws Exception {
        Scripture saved = repository.save(new Scripture("John", 3, 16, null, "Text", null, null));

        mockMvc.perform(delete("/api/scriptures/" + saved.getId()).with(csrf().asHeader()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/scriptures/" + saved.getId())
                        .with(user("someone").roles("USER")).with(csrf().asHeader()))
                .andExpect(status().isForbidden());

        assertThat(repository.existsById(saved.getId())).isTrue();
    }

    @Test
    void unknownIdReturns404() throws Exception {
        mockMvc.perform(get("/api/scriptures/999999"))
                .andExpect(status().isNotFound());
    }
}
