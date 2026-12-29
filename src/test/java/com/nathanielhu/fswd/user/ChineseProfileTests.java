package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Locale;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.nathanielhu.fswd.i18n.SupportedLocales;

/**
 * The name and location in Traditional Chinese: saved from the My Account form, and shown on the Discover cards
 * instead of the English ones, but only to people viewing the site in Traditional Chinese.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Accounts created by a test are removed afterwards
class ChineseProfileTests {

    private static final Cookie CHINESE = new Cookie("lang", "zh-TW");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void createUsers() {
        repository.saveAndFlush(new UserAccount("alice", "{noop}unused", Role.USER));
        repository.saveAndFlush(new UserAccount("bob", "{noop}unused", Role.USER));
    }

    // Alice's profile: English name and location, and whatever else is given (name-value pairs)
    private ResultActions saveAlice(String... fields) throws Exception {
        MockHttpServletRequestBuilder request = post("/account/profile").with(user("alice")).with(csrf())
                .param("firstName", "Alice").param("lastName", "Wang").param("location", "Taipei, Taiwan");
        for (int i = 0; i < fields.length; i += 2) {
            request.param(fields[i], fields[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private ResultActions bobsFeed(boolean inChinese) throws Exception {
        MockHttpServletRequestBuilder request = get("/discover").with(user("bob"));
        return mockMvc.perform(inChinese ? request.cookie(CHINESE) : request).andExpect(status().isOk());
    }

    // ---------- The My Account form ----------

    @Test
    void theChineseFieldsAreSavedAndShownAgain() throws Exception {
        saveAlice("firstNameZh", " 小明 ", "lastNameZh", "王", "locationZh", "臺灣臺北")
                .andExpect(redirectedUrl("/account?profileSaved"));

        entityManager.flush();
        entityManager.clear();
        var alice = repository.findByUsername("alice").orElseThrow();
        assertThat(List.of(alice.getFirstNameZh(), alice.getLastNameZh(), alice.getLocationZh()))
                .containsExactly("小明", "王", "臺灣臺北");
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(containsString("name=\"firstNameZh\"")))
                .andExpect(content().string(containsString("value=\"小明\"")))
                .andExpect(content().string(containsString("value=\"王\"")))
                .andExpect(content().string(containsString("value=\"臺灣臺北\"")))
                .andExpect(content().string(containsString("<span>First name in Traditional Chinese</span>")));
    }

    @Test
    void theChineseFieldsCanBeClearedAndAreOptional() throws Exception {
        saveAlice("firstNameZh", "小明", "locationZh", "臺北");
        saveAlice("firstNameZh", " ", "locationZh", "").andExpect(redirectedUrl("/account?profileSaved"));

        var alice = repository.findByUsername("alice").orElseThrow();
        assertThat(alice.getFirstNameZh()).isNull();
        assertThat(alice.getLocationZh()).isNull();
    }

    @Test
    void chineseValuesThatAreTooLongAreRefused() throws Exception {
        saveAlice("firstNameZh", "名".repeat(51), "lastNameZh", "姓".repeat(51), "locationZh", "地".repeat(101))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("profileForm", "firstNameZh", "lastNameZh", "locationZh"));
    }

    @Test
    void theFormExplainsTheChineseFieldsInBothLanguages() throws Exception {
        mockMvc.perform(get("/account").with(user("alice")).cookie(CHINESE))
                .andExpect(content().string(containsString("<span>中文名字</span>")))
                .andExpect(content().string(containsString("<span>中文姓氏</span>")))
                .andExpect(content().string(containsString("<span>中文所在地</span>")))
                .andExpect(content().string(containsString("您也可以填寫繁體中文的姓名和所在地。")));
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(containsString("You can also give your name and location in "
                        + "Traditional Chinese.")));
    }

    // ---------- The Discover cards ----------

    @Test
    void chineseViewersSeeTheChineseNameAndLocation() throws Exception {
        saveAlice("firstNameZh", "小明", "lastNameZh", "王", "locationZh", "臺灣臺北");

        // Family name first, without a space
        bobsFeed(true)
                .andExpect(content().string(containsString("<dd>王小明</dd>")))
                .andExpect(content().string(containsString("<dd>臺灣臺北</dd>")))
                .andExpect(content().string(not(containsString("Alice"))))
                .andExpect(content().string(not(containsString("Taipei"))));
        bobsFeed(false)
                .andExpect(content().string(containsString("<dd>Alice Wang</dd>")))
                .andExpect(content().string(containsString("<dd>Taipei, Taiwan</dd>")))
                .andExpect(content().string(not(containsString("王"))))
                .andExpect(content().string(not(containsString("臺灣"))));
    }

    @Test
    void theUsersOwnCardFollowsTheLanguageToo() throws Exception {
        saveAlice("lastNameZh", "王", "firstNameZh", "小明");

        mockMvc.perform(get("/discover").with(user("alice")).cookie(CHINESE))
                .andExpect(content().string(containsString("<dd>王小明</dd>")));
        mockMvc.perform(get("/discover").with(user("alice")))
                .andExpect(content().string(containsString("<dd>Alice Wang</dd>")));
    }

    @Test
    void chineseViewersSeeTheEnglishWhenThereIsNoChinese() throws Exception {
        saveAlice();

        bobsFeed(true)
                .andExpect(content().string(containsString("<dd>Alice Wang</dd>")))
                .andExpect(content().string(containsString("<dd>Taipei, Taiwan</dd>")));
    }

    @Test
    void aChineseNameIsNotMixedWithTheEnglishOne() throws Exception {
        saveAlice("lastNameZh", "王");

        bobsFeed(true)
                .andExpect(content().string(containsString("<dd>王</dd>")))
                .andExpect(content().string(not(containsString("Alice"))))
                // The location falls back on its own
                .andExpect(content().string(containsString("<dd>Taipei, Taiwan</dd>")));
    }

    @Test
    void makePrivateHidesTheChineseFieldsToo() throws Exception {
        saveAlice("firstNameZh", "小明", "lastNameZh", "王", "locationZh", "臺灣臺北",
                "lastNamePrivate", "true", "locationPrivate", "true");

        bobsFeed(true)
                .andExpect(content().string(containsString("<dd>小明</dd>")))
                .andExpect(content().string(not(containsString("王"))))
                .andExpect(content().string(not(containsString("臺灣臺北"))))
                .andExpect(content().string(not(containsString("Taipei"))));

        saveAlice("firstNameZh", "小明", "lastNameZh", "王", "firstNamePrivate", "true", "lastNamePrivate", "true");
        bobsFeed(true)
                .andExpect(content().string(not(containsString("小明"))))
                .andExpect(content().string(not(containsString("王"))))
                .andExpect(content().string(not(containsString("Alice"))));
    }

    // ---------- PublicProfile ----------

    private static PublicProfile profile(String firstName, String lastName, String firstNameZh, String lastNameZh,
            String location, String locationZh) {
        return new PublicProfile("alice", firstName, lastName, firstNameZh, lastNameZh, null, location, locationZh,
                null, null, List.of(), true, true);
    }

    @Test
    void theNameAndLocationArePickedByLanguage() {
        Locale chinese = SupportedLocales.TRADITIONAL_CHINESE;
        var both = profile("Ming", "Wang", "小明", "王", "Taipei", "臺北");

        assertThat(both.nameIn(chinese)).isEqualTo("王小明");
        assertThat(both.locationIn(chinese)).isEqualTo("臺北");
        for (Locale other : new Locale[] { SupportedLocales.ENGLISH, Locale.SIMPLIFIED_CHINESE, Locale.FRENCH }) {
            assertThat(both.nameIn(other)).as("%s", other).isEqualTo("Ming Wang");
            assertThat(both.locationIn(other)).as("%s", other).isEqualTo("Taipei");
        }

        assertThat(profile("Ming", "Wang", "小明", null, null, null).nameIn(chinese)).isEqualTo("小明");
        assertThat(profile("Ming", "Wang", null, null, "Taipei", null).nameIn(chinese)).isEqualTo("Ming Wang");
        assertThat(profile(null, null, null, null, null, null).nameIn(chinese)).isNull();
        assertThat(profile(null, null, null, null, "Taipei", null).locationIn(chinese)).isEqualTo("Taipei");
    }

    @Test
    void someoneWhoOnlyGaveChineseDetailsIsStillListed() {
        assertThat(profile(null, null, "小明", null, null, null).hasDetails()).isTrue();
        assertThat(profile(null, null, null, null, null, "臺北").hasDetails()).isTrue();
        assertThat(profile(null, null, null, null, null, null).hasDetails()).isFalse();
    }
}
