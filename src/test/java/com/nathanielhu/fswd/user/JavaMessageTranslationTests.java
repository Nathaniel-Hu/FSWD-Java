package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.Errors;
import org.springframework.validation.SimpleErrors;

import com.nathanielhu.fswd.i18n.SupportedLocales;

/**
 * The texts that Java makes (mistakes under form fields, the requirement checklists and emails) in both
 * languages. English is what the other tests check, so it's only checked here where it's about the language itself.
 */
@SpringBootTest(properties = { "spring.mail.host=mail.example", "app.mail-from=site@example.com" })
@AutoConfigureMockMvc
@Transactional // Accounts created by a test are removed afterwards
class JavaMessageTranslationTests {

    private static final Cookie CHINESE = new Cookie("lang", "zh-TW");
    private static final String PASSWORD = "Correct-h0rse";
    private static final Locale ENGLISH = SupportedLocales.ENGLISH;
    private static final Locale ZH = SupportedLocales.TRADITIONAL_CHINESE;

    @MockitoBean
    private JavaMailSender mailSender;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MessageSource messages;

    @Autowired
    private UserAccountRepository repository;

    @Autowired
    @Qualifier("applicationTaskExecutor")
    private AsyncTaskExecutor executor;

    @BeforeEach
    void createUsers() {
        for (String name : new String[] { "alice", "bob" }) {
            var account = new UserAccount(name, "{noop}unused", Role.USER);
            account.setPendingEmail(name + "@example.com");
            account.confirmPendingEmail();
            repository.saveAndFlush(account);
        }
    }

    private ResultActions signUpInChinese(String username, String email, String password, String again)
            throws Exception {
        return mockMvc.perform(post("/signup").cookie(CHINESE).with(csrf()).param("username", username)
                .param("email", email).param("password", password).param("confirmPassword", again));
    }

    private ResultActions inChinese(String path, String name, String value) throws Exception {
        return mockMvc.perform(post(path).cookie(CHINESE).with(user("alice")).with(csrf()).param(name, value));
    }

    // ---------- The checklists and the mistakes found on sign-up ----------

    @Test
    void theSignupChecklistsAreInChinese() throws Exception {
        mockMvc.perform(get("/signup").cookie(CHINESE))
                .andExpect(content().string(containsString("<span>3 至 30 個字元</span>")))
                .andExpect(content().string(containsString("<span>只能使用字母（a-z）、數字、連字號和底線</span>")))
                .andExpect(content().string(containsString("<span>有效的電子郵件地址，例如 name@example.com</span>")))
                .andExpect(content().string(containsString("<span>至少 1 個大寫字母</span>")))
                .andExpect(content().string(containsString("<span>至少 1 個特殊字元，例如 ! ? # 或 -</span>")))
                .andExpect(content().string(not(containsString("At least 1"))));
    }

    @Test
    void unmetRequirementsAreListedInChinese() throws Exception {
        signUpInChinese("a!", "nope", "password", "password")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "還需要符合：3 至 30 個字元；只能使用字母（a-z）、數字、連字號和底線。")))
                .andExpect(content().string(containsString("還需要符合：有效的電子郵件地址，例如 name@example.com。")))
                .andExpect(content().string(containsString(
                        "還需要符合：至少 1 個大寫字母；至少 1 個數字；至少 1 個特殊字元，例如 ! ? # 或 -。")))
                .andExpect(content().string(not(containsString("Still needed"))));
    }

    @Test
    void aSingleUnmetRequirementHasNoSeparator() throws Exception {
        signUpInChinese("alice2", "alice2@example.com", "Password!", "Password!")
                .andExpect(content().string(containsString("還需要符合：至少 1 個數字。")));
    }

    @Test
    void theOtherSignupMistakesAreInChinese() throws Exception {
        signUpInChinese("alice", "new@example.com", PASSWORD, PASSWORD)
                .andExpect(content().string(containsString("這個使用者名稱已被使用。")));
        signUpInChinese("carol", "alice@example.com", PASSWORD, PASSWORD)
                .andExpect(content().string(containsString("已經有帳戶使用這個電子郵件地址了。")));
        signUpInChinese("carol", "carol@example.com", PASSWORD, "Another-h0rse")
                .andExpect(content().string(containsString("兩次輸入的密碼不一致。")));
        signUpInChinese("carol", "a".repeat(250) + "@example.com", PASSWORD, PASSWORD)
                .andExpect(content().string(containsString("請使用較短的電子郵件地址。")));
        signUpInChinese("carol", "carol@example.com", "Aa1!" + "é".repeat(40), "Aa1!" + "é".repeat(40))
                .andExpect(content().string(containsString("請使用較短的密碼（帶重音符號的字母和表情符號會算作超過 1 個字元）。")));
    }

    @Test
    void mistakesWithTheCookieOffAreStillEnglish() throws Exception {
        mockMvc.perform(post("/signup").with(csrf()).param("username", "alice").param("email", "new@example.com")
                        .param("password", PASSWORD).param("confirmPassword", PASSWORD))
                .andExpect(content().string(containsString("That username is taken.")))
                .andExpect(content().string(not(containsString("這個使用者名稱"))));
    }

    @Test
    void theRequirementListReadsTheLanguageOfTheMessageLookup() {
        Errors errors = new SimpleErrors(new SignupForm("a!", "x@example.com", "Aa1!aaaa", "Aa1!aaaa"));
        Requirement.checkUsername("a!", errors);

        var error = errors.getFieldError("username");
        // The error itself is in English, and only turns into Chinese when a page looks it up
        assertThat(error.getDefaultMessage())
                .isEqualTo("Still needed: 3 to 30 characters; Only letters (a-z), numbers, hyphens and underscores.");
        assertThat(messages.getMessage(error, ENGLISH))
                .isEqualTo("Still needed: 3 to 30 characters; Only letters (a-z), numbers, hyphens and underscores.");
        assertThat(messages.getMessage(error, ZH))
                .isEqualTo("還需要符合：3 至 30 個字元；只能使用字母（a-z）、數字、連字號和底線。");
    }

    // ---------- Mistakes on the My Account page ----------

    @Test
    void profileMistakesAreInChinese() throws Exception {
        inChinese("/account/profile", "location", "x".repeat(101))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("最多只能使用 100 個字元。")));
        inChinese("/account/profile", "linkedinUrl", "https://example.com/me")
                .andExpect(content().string(containsString("請輸入 LinkedIn 個人檔案的連結，例如 linkedin.com/in/your-name。")));
        inChinese("/account/profile", "githubUrl", "https://example.com/me")
                .andExpect(content().string(containsString("請輸入 GitHub 個人檔案的連結，例如 github.com/your-name。")));
    }

    @Test
    void tagMistakesAreInChinese() throws Exception {
        inChinese("/account/tags", "tag", "")
                .andExpect(content().string(containsString("請輸入標籤。")));
        inChinese("/account/tags", "tag", "x".repeat(31))
                .andExpect(content().string(containsString("最多只能使用 30 個字元。")));
        inChinese("/account/tags", "tag", "a,b")
                .andExpect(content().string(containsString(
                        "只能使用字母、數字、空格，以及 + # . &amp; &#39; - 這些符號，且至少要有一個字母或數字。")));
        inChinese("/account/tags", "tag", "Java");
        inChinese("/account/tags", "tag", "java")
                .andExpect(content().string(containsString("您已經有這個標籤了。")));
    }

    @Test
    void emailChangeMistakesAreInChinese() throws Exception {
        mockMvc.perform(post("/account/email").cookie(CHINESE).with(user("alice")).with(csrf())
                        .param("email", "bob@example.com").param("currentPassword", "unused"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("已經有帳戶使用這個電子郵件地址了。")));
        mockMvc.perform(post("/account/email").cookie(CHINESE).with(user("alice")).with(csrf())
                        .param("email", "new@example.com").param("currentPassword", "wrong"))
                .andExpect(content().string(containsString("密碼錯誤。")));
    }

    @Test
    void messagesWithMinutesAreInBothLanguages() {
        assertThat(messages.getMessage("validation.password.tooMany", new Object[] { 7L }, ENGLISH))
                .isEqualTo("Too many wrong passwords. Try again in 7 min.");
        assertThat(messages.getMessage("validation.password.tooMany", new Object[] { 7L }, ZH))
                .isEqualTo("錯誤密碼次數過多，請於 7 分鐘後再試。");
        assertThat(messages.getMessage("validation.email.tooManyLinks", new Object[] { 7L }, ENGLISH))
                .isEqualTo("We've sent too many links. Try again in 7 min.");
        assertThat(messages.getMessage("validation.email.tooManyLinks", new Object[] { 7L }, ZH))
                .isEqualTo("我們已寄出過多連結，請於 7 分鐘後再試。");
    }

    // ---------- Emails ----------

    private SimpleMailMessage sentEmail() {
        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5000)).send(message.capture());
        clearInvocations(mailSender);
        return message.getValue();
    }

    @Test
    void theConfirmationEmailIsInTheLanguageOfTheSignup() throws Exception {
        signUpInChinese("carol", "carol@example.com", PASSWORD, PASSWORD);

        SimpleMailMessage email = sentEmail();
        assertThat(email.getSubject()).isEqualTo("請確認您的電子郵件地址");
        assertThat(email.getText()).startsWith("carol 您好，\n\n請使用下列連結，確認這是您的電子郵件地址：\n\n")
                .contains("https://site.example/confirm-email?token=")
                .contains("此連結將於 24 小時後失效。如果您沒有提出此要求，請忽略這封郵件。\n")
                .doesNotContain("Hi ");
    }

    @Test
    void theConfirmationEmailIsInEnglishByDefault() throws Exception {
        mockMvc.perform(post("/signup").with(csrf()).param("username", "carol").param("email", "carol@example.com")
                .param("password", PASSWORD).param("confirmPassword", PASSWORD));

        SimpleMailMessage email = sentEmail();
        assertThat(email.getSubject()).isEqualTo("Confirm your email address");
        assertThat(email.getText()).startsWith("Hi carol,\n\nUse this link to confirm that this is your email "
                        + "address:\n\nhttps://site.example/confirm-email?token=")
                .contains("The link expires in 24 hours. If you didn't ask for it, you can ignore this email.\n");
    }

    @Test
    void thePasswordEmailIsInTheLanguageOfTheRequest() throws Exception {
        mockMvc.perform(post("/forgot-password").cookie(CHINESE).with(csrf()).param("email", "alice@example.com"));

        SimpleMailMessage chinese = sentEmail();
        assertThat(chinese.getSubject()).isEqualTo("設定新密碼");
        assertThat(chinese.getText()).startsWith("alice 您好，\n\n請使用下列連結，為您的帳戶設定新密碼：\n\n")
                .contains("https://site.example/new-password?token=")
                .contains("分鐘後失效。如果您沒有提出此要求，請忽略這封郵件，您的密碼不會有任何變動。\n");

        // The link is only sent again after a wait, so use the other account
        mockMvc.perform(post("/forgot-password").with(csrf()).param("email", "bob@example.com"));
        SimpleMailMessage english = sentEmail();
        assertThat(english.getSubject()).isEqualTo("Set a new password");
        assertThat(english.getText()).startsWith("Hi bob,\n\nUse this link to set a new password for your account:")
                .contains("If you didn't ask for it, you can ignore this email: your password stays the same.\n");
    }

    @Test
    void anEmailToABogusLanguageIsEnglish() throws Exception {
        mockMvc.perform(post("/forgot-password").cookie(new Cookie("lang", "fr")).with(csrf())
                .param("email", "alice@example.com"));

        assertThat(sentEmail().getSubject()).isEqualTo("Set a new password");
    }

    // The other places that send the same emails: each one is in the language of the page it's sent from

    @Test
    void theConfirmationEmailSentAgainIsInChinese() throws Exception {
        var carol = new UserAccount("carol", "{noop}unused", Role.USER);
        carol.setPendingEmail("carol@example.com");
        repository.saveAndFlush(carol);

        mockMvc.perform(post("/check-email").cookie(CHINESE).with(csrf())
                .sessionAttr(ConfirmEmailController.UNCONFIRMED_USERNAME, "carol"));

        SimpleMailMessage email = sentEmail();
        assertThat(email.getTo()).containsExactly("carol@example.com");
        assertThat(email.getSubject()).isEqualTo("請確認您的電子郵件地址");
        assertThat(email.getText()).startsWith("carol 您好，");
    }

    @Test
    void thePasswordEmailFromMyAccountIsInChinese() throws Exception {
        mockMvc.perform(post("/account/password-link").cookie(CHINESE).with(user("alice")).with(csrf()));

        SimpleMailMessage email = sentEmail();
        assertThat(email.getTo()).containsExactly("alice@example.com");
        assertThat(email.getSubject()).isEqualTo("設定新密碼");
        assertThat(email.getText()).startsWith("alice 您好，");
    }

    @Test
    void theConfirmationEmailForAChangedAddressIsInChinese() throws Exception {
        mockMvc.perform(post("/account/email").cookie(CHINESE).with(user("alice")).with(csrf())
                .param("email", "alice.new@example.com").param("currentPassword", "unused"));

        SimpleMailMessage email = sentEmail();
        assertThat(email.getTo()).containsExactly("alice.new@example.com");
        assertThat(email.getSubject()).isEqualTo("請確認您的電子郵件地址");
        assertThat(email.getText()).startsWith("alice 您好，");
    }

    @Test
    void backgroundTasksKeepTheLanguageOfWhoStartedThem() throws Exception {
        LocaleContextHolder.setLocale(ZH);
        try {
            var language = new CompletableFuture<Locale>();
            executor.execute(() -> language.complete(LocaleContextHolder.getLocale()));
            assertThat(language.get(5, TimeUnit.SECONDS)).isEqualTo(ZH);
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    void noEmailIsSentForAMistake() throws Exception {
        signUpInChinese("a!", "nope", "x", "y");

        verify(mailSender, after(300).never()).send(any(SimpleMailMessage.class));
    }

    // ---------- Every message the Java code asks for exists ----------

    private static final Pattern KEY_IN_JAVA = Pattern.compile(
            "\"((?:validation|requirement)\\.[A-Za-z.]+)\"|\\{((?:validation|requirement)\\.[A-Za-z.]+)}");

    private static Properties load(String file) throws IOException {
        var properties = new Properties();
        try (var in = new ClassPathResource(file).getInputStream();
                var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }

    @Test
    void everyMessageKeyInTheJavaCodeIsInBothLanguages() throws IOException {
        var keys = new TreeSet<String>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                KEY_IN_JAVA.matcher(Files.readString(file, StandardCharsets.UTF_8)).results()
                        .forEach(match -> keys.add(match.group(1) != null ? match.group(1) : match.group(2)));
            }
        }
        for (var requirements : List.of(Requirement.USERNAME, Requirement.EMAIL, Requirement.PASSWORD)) {
            requirements.forEach(requirement -> keys.add(requirement.messageKey()));
        }
        keys.addAll(List.of("email.confirm.subject", "email.confirm.body", "email.password.subject",
                "email.password.body"));

        assertThat(keys).hasSizeGreaterThan(15);
        Properties english = load("messages.properties");
        Properties chinese = load("messages_zh_TW.properties");
        assertThat(english.stringPropertyNames()).containsAll(keys);
        assertThat(chinese.stringPropertyNames()).containsAll(keys);
    }

    @Test
    void everyRequirementTextIsTheEnglishMessage() {
        for (var requirements : List.of(Requirement.USERNAME, Requirement.EMAIL, Requirement.PASSWORD)) {
            for (Requirement requirement : requirements) {
                assertThat(messages.getMessage(requirement.messageKey(), null, ENGLISH)).isEqualTo(requirement.text());
                assertThat(messages.getMessage(requirement.messageKey(), null, ZH)).isNotEqualTo(requirement.text());
            }
        }
    }
}
