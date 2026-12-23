package com.nathanielhu.fswd.user;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Discover and My Account pages in Traditional Chinese. English is what the other tests of these pages
 * check, so it's only checked here where a text could have changed by being translated. The heading and intro
 * of each page come from discover.yml and account.yml (see ContentTranslationTests).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional // Accounts, follows and blocks created by a test are removed afterwards
class DiscoverAccountTranslationTests {

    private static final Cookie CHINESE = new Cookie("lang", "zh-TW");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository repository;

    @Autowired
    private FollowService follows;

    @Autowired
    private BlockService blocks;

    @BeforeEach
    void createUsers() {
        // Everyone has a tag, so they're listed in the feed
        for (String name : new String[] { "alice", "bob", "carol" }) {
            var account = new UserAccount(name, "{noop}unused", Role.USER);
            account.addTag("Java");
            repository.saveAndFlush(account);
        }
    }

    private ResultActions chinese(String path, String username) throws Exception {
        return mockMvc.perform(get(path).cookie(CHINESE).with(user(username))).andExpect(status().isOk());
    }

    // ---------- Discover ----------

    @Test
    void theFeedIsInChinese() throws Exception {
        chinese("/discover", "alice")
                .andExpect(content().string(containsString("aria-label=\"探索分頁\"")))
                .andExpect(content().string(containsString(">動態</a>")))
                .andExpect(content().string(containsString(">追蹤者</a>")))
                .andExpect(content().string(containsString(">追蹤中</a>")))
                .andExpect(content().string(containsString(">已封鎖</a>")))
                .andExpect(content().string(containsString("<label for=\"profile-search-input\">依使用者名稱或標籤搜尋</label>")))
                .andExpect(content().string(containsString(">搜尋</button>")))
                .andExpect(content().string(containsString("<h2>我的個人檔案</h2>")))
                .andExpect(content().string(containsString("空白和設為私人的欄位（包括標籤）不會顯示。您可以在")))
                .andExpect(content().string(containsString(">我的帳戶</a>")))
                .andExpect(content().string(containsString("頁面變更。")))
                .andExpect(content().string(containsString("<h2>其他人</h2>")))
                .andExpect(content().string(containsString("<dt>使用者名稱</dt>")))
                .andExpect(content().string(containsString("<dt>標籤</dt>")))
                .andExpect(content().string(containsString(">追蹤</button>")))
                .andExpect(content().string(containsString("aria-label=\"追蹤 bob\"")))
                .andExpect(content().string(containsString(">封鎖</button>")))
                .andExpect(content().string(containsString("aria-label=\"封鎖 bob\"")))
                .andExpect(content().string(not(containsString("Other People"))))
                .andExpect(content().string(not(containsString(">Follow</button>"))));
    }

    @Test
    void aFollowedCardOffersUnfollowInChinese() throws Exception {
        follows.follow("alice", "bob");

        chinese("/discover", "alice")
                .andExpect(content().string(containsString(">取消追蹤</button>")))
                .andExpect(content().string(containsString("aria-label=\"取消追蹤 bob\"")));
    }

    @Test
    void theSearchClearLinkAndNoMatchMessagesAreInChinese() throws Exception {
        chinese("/discover?q=zzz", "alice")
                .andExpect(content().string(containsString(">清除</a>")))
                .andExpect(content().string(containsString("value=\"zzz\"")))
                .andExpect(content().string(containsString("動態中沒有符合搜尋條件的人。")));
        chinese("/discover/followers?q=zzz", "alice")
                .andExpect(content().string(containsString("沒有符合搜尋條件的追蹤者。")));
        chinese("/discover/following?q=zzz", "alice")
                .andExpect(content().string(containsString("您追蹤的人當中沒有符合搜尋條件的。")));
        chinese("/discover/blocked?q=zzz", "alice")
                .andExpect(content().string(containsString("您封鎖的人當中沒有符合搜尋條件的。")));
    }

    @Test
    void theFollowersFollowingAndBlockedTabsAreInChinese() throws Exception {
        chinese("/discover/followers", "alice")
                .andExpect(content().string(containsString("<h2>追蹤者</h2>")))
                .andExpect(content().string(containsString("目前還沒有人追蹤您。")));
        chinese("/discover/following", "alice")
                .andExpect(content().string(containsString("<h2>追蹤中</h2>")))
                .andExpect(content().string(containsString("您還沒有追蹤任何人。請到")))
                .andExpect(content().string(containsString("尋找您想追蹤的人。")));
        chinese("/discover/blocked", "alice")
                .andExpect(content().string(containsString("<h2>已封鎖</h2>")))
                .andExpect(content().string(containsString("您封鎖的人不會出現在動態、追蹤者和追蹤中。")))
                .andExpect(content().string(containsString("您還沒有封鎖任何人。")));
    }

    @Test
    void theButtonsOnTheOtherTabsAreInChinese() throws Exception {
        follows.follow("alice", "bob");
        follows.follow("alice", "carol");
        follows.follow("bob", "alice");
        blocks.block("alice", "carol");

        chinese("/discover/following", "alice")
                .andExpect(content().string(containsString("aria-label=\"取消追蹤 bob\"")))
                .andExpect(content().string(containsString("aria-label=\"封鎖 bob\"")));
        chinese("/discover/followers", "alice")
                .andExpect(content().string(containsString("aria-label=\"封鎖 bob\"")));
        chinese("/discover/blocked", "alice")
                .andExpect(content().string(containsString(">解除封鎖</button>")))
                .andExpect(content().string(containsString("aria-label=\"解除封鎖 carol\"")));
    }

    @Test
    void discoverStaysEnglishByDefault() throws Exception {
        mockMvc.perform(get("/discover").with(user("alice")))
                .andExpect(content().string(containsString("<h2>Other People</h2>")))
                .andExpect(content().string(containsString("aria-label=\"Follow bob\"")))
                .andExpect(content().string(containsString("aria-label=\"Block bob\"")))
                .andExpect(content().string(containsString("<dt>Username</dt>")))
                .andExpect(content().string(not(containsString("其他人"))));
    }

    // ---------- My Account ----------

    @Test
    void theAccountDetailsAndProfileFormAreInChinese() throws Exception {
        chinese("/account", "alice")
                .andExpect(content().string(containsString("<h2>詳細資料</h2>")))
                .andExpect(content().string(containsString("<dt>使用者名稱</dt>")))
                .andExpect(content().string(containsString("<dd>尚未設定</dd>")))
                .andExpect(content().string(containsString("<h2>個人檔案</h2>")))
                .andExpect(content().string(containsString("請勾選「設為私人」。")))
                .andExpect(content().string(containsString("<span>名字</span>")))
                .andExpect(content().string(containsString("<span>姓氏</span>")))
                .andExpect(content().string(containsString("<span>所在地</span>")))
                .andExpect(content().string(containsString("（請在下方新增）")))
                .andExpect(content().string(containsString("placeholder=\"城市、國家\"")))
                .andExpect(content().string(containsString("aria-label=\"設為私人：名字\"")))
                .andExpect(content().string(containsString("aria-label=\"設為私人：電子郵件\"")))
                .andExpect(content().string(containsString("aria-label=\"設為私人：LinkedIn\"")))
                .andExpect(content().string(containsString("<span>設為私人</span>")))
                .andExpect(content().string(containsString(">儲存個人檔案</button>")))
                .andExpect(content().string(not(containsString("Make private"))))
                .andExpect(content().string(not(containsString("Save profile"))));
        chinese("/account?profileSaved", "alice")
                .andExpect(content().string(containsString("您的個人檔案已儲存。")));
    }

    @Test
    void theSearchSettingsAreInChinese() throws Exception {
        chinese("/account?searchSaved", "alice")
                .andExpect(content().string(containsString("<h2>搜尋</h2>")))
                .andExpect(content().string(containsString("其他人可以在探索頁面中")))
                .andExpect(content().string(containsString("您的搜尋設定已儲存。")))
                .andExpect(content().string(containsString("不讓人透過搜尋找到我的使用者名稱")))
                .andExpect(content().string(containsString("不讓人透過搜尋找到我的標籤")))
                .andExpect(content().string(containsString("aria-label=\"不在搜尋中顯示：使用者名稱\"")))
                .andExpect(content().string(containsString("aria-label=\"不在搜尋中顯示：標籤\"")))
                .andExpect(content().string(containsString(">儲存搜尋設定</button>")));
    }

    @Test
    void theTagsSectionIsInChinese() throws Exception {
        var alice = repository.findByUsername("alice").orElseThrow();
        alice.addTag("Spring Boot");
        repository.saveAndFlush(alice);

        chinese("/account?tagAdded&tagSaved&tagDeleted&tagsPrivacySaved", "alice")
                .andExpect(content().string(containsString("<h2>標籤</h2>")))
                .andExpect(content().string(containsString("最多可以新增 20 個關於自己的標籤")))
                .andExpect(content().string(containsString("已新增您的標籤。")))
                .andExpect(content().string(containsString("已儲存您的標籤。")))
                .andExpect(content().string(containsString("已刪除您的標籤。")))
                .andExpect(content().string(containsString("您的標籤隱私設定已儲存。")))
                .andExpect(content().string(containsString("aria-label=\"設為私人：標籤\"")))
                .andExpect(content().string(containsString(">儲存隱私設定</button>")))
                .andExpect(content().string(containsString("<span class=\"visually-hidden\">標籤：Spring Boot</span>")))
                .andExpect(content().string(containsString("aria-label=\"儲存標籤：Spring Boot\"")))
                .andExpect(content().string(containsString("aria-label=\"刪除標籤：Spring Boot\"")))
                .andExpect(content().string(containsString(">儲存</button>")))
                .andExpect(content().string(containsString(">刪除</button>")))
                .andExpect(content().string(containsString("<span class=\"visually-hidden\">新標籤</span>")))
                .andExpect(content().string(containsString("placeholder=\"新標籤，例如 Spring Boot\"")))
                .andExpect(content().string(containsString(">新增標籤</button>")))
                .andExpect(content().string(not(containsString("No tags yet."))));
    }

    @Test
    void theEmptyAndFullTagStatesAreInChinese() throws Exception {
        repository.saveAndFlush(new UserAccount("dave", "{noop}unused", Role.USER)); // No tags
        chinese("/account", "dave")
                .andExpect(content().string(containsString("還沒有標籤。")));

        var carol = repository.findByUsername("carol").orElseThrow();
        for (int i = 0; i < UserAccount.TAGS_MAX; i++) {
            carol.addTag("Tag" + i);
        }
        repository.saveAndFlush(carol);
        chinese("/account", "carol")
                .andExpect(content().string(containsString("您的標籤數量已達上限。請先刪除一個，才能再新增。")))
                .andExpect(content().string(not(containsString(">新增標籤</button>"))));
    }

    @Test
    void thePasswordAndEmailSectionsAreInChinese() throws Exception {
        chinese("/account", "alice")
                .andExpect(content().string(containsString("<h2>密碼</h2>")))
                .andExpect(content().string(containsString("請先在下方新增電子郵件地址，才能變更或重設密碼。")))
                .andExpect(content().string(containsString("<h2>新增電子郵件地址</h2>")))
                .andExpect(content().string(containsString("<span>新的電子郵件地址</span>")))
                .andExpect(content().string(containsString("<span>目前的密碼</span>")))
                .andExpect(content().string(containsString(">寄送確認連結</button>")));

        var bob = repository.findByUsername("bob").orElseThrow();
        bob.setPendingEmail("bob@example.com");
        bob.confirmPendingEmail();
        bob.setPendingEmail("bob2@example.com");
        repository.saveAndFlush(bob);
        chinese("/account?sent&emailConfirmed", "bob")
                .andExpect(content().string(containsString("我們已將連結寄到您的電子郵件地址。沒收到嗎？")))
                .andExpect(content().string(containsString("若要變更密碼，請讓我們將連結寄到")))
                .andExpect(content().string(containsString("<strong>bob@example.com</strong>")))
                .andExpect(content().string(containsString(">寄連結給我</button>")))
                .andExpect(content().string(containsString("<h2>變更電子郵件地址</h2>")))
                .andExpect(content().string(containsString("您的新電子郵件地址已確認。")))
                .andExpect(content().string(containsString("我們已將連結寄到")))
                .andExpect(content().string(containsString("<strong>bob2@example.com</strong>")))
                .andExpect(content().string(containsString("。請開啟連結以確認此地址。")))
                .andExpect(content().string(containsString("（請在下方變更）")));
    }

    @Test
    void theAdminNoteIsInChinese() throws Exception {
        mockMvc.perform(get("/account").cookie(CHINESE).with(user("test-admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("這是管理員帳戶。其密碼是在網站啟動時由 ADMIN_PASSWORD 設定")));
    }

    @Test
    void accountStaysEnglishByDefault() throws Exception {
        mockMvc.perform(get("/account").with(user("alice")))
                .andExpect(content().string(containsString("<span>First name</span>")))
                .andExpect(content().string(containsString("aria-label=\"Make private: First name\"")))
                .andExpect(content().string(containsString("placeholder=\"City, Country\"")))
                .andExpect(content().string(containsString("Add up to 20 tags about yourself")))
                .andExpect(content().string(containsString("aria-label=\"Hide from search: Username\"")))
                .andExpect(content().string(containsString("<h2>Add an email address</h2>")))
                .andExpect(content().string(not(containsString("名字"))));
    }
}
