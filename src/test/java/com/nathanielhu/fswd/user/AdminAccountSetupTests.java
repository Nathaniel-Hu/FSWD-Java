package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

@DataJpaTest
@ExtendWith(OutputCaptureExtension.class)
class AdminAccountSetupTests {

    private final PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();

    @Autowired
    private UserAccountRepository repository;

    @BeforeEach
    void startEmpty() {
        repository.deleteAll();
        repository.flush();
    }

    // What happens when the app starts with this ADMIN_USERNAME and ADMIN_PASSWORD
    private void start(String username, String password) {
        new AdminAccountSetup(repository, encoder, username, password).run(null);
        repository.flush();
    }

    private UserAccount account(String username) {
        return repository.findByUsername(username).orElseThrow();
    }

    @Test
    void createsTheAdminWithAHashedPassword() {
        start("Boss", "first-password");

        assertThat(account("boss").getRole()).isEqualTo(Role.ADMIN);
        assertThat(account("boss").getPasswordHash()).startsWith("{bcrypt}").doesNotContain("first-password");
        assertThat(encoder.matches("first-password", account("boss").getPasswordHash())).isTrue();
    }

    @Test
    void restartingOnlyChangesThePasswordIfADifferentOneIsConfigured() {
        start("boss", "first-password");
        String hash = account("boss").getPasswordHash();

        start("boss", "first-password");
        start("boss", "");
        assertThat(account("boss").getPasswordHash()).isEqualTo(hash);

        start("boss", "second-password");
        assertThat(encoder.matches("second-password", account("boss").getPasswordHash())).isTrue();
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void withoutAPasswordANewAdminGetsARandomOneFromTheLog(CapturedOutput output) {
        start("boss", "");

        String password = output.getOut().replaceAll("(?s).*Created admin 'boss' with password: (\\S+).*", "$1");
        assertThat(encoder.matches(password, account("boss").getPasswordHash())).isTrue();
    }

    @Test
    void aRegularUserWithTheAdminsNameCannotKeepTheirPassword() {
        repository.save(new UserAccount("boss", encoder.encode("strangers-password"), Role.USER));

        start("boss", "");

        assertThat(account("boss").getRole()).isEqualTo(Role.ADMIN);
        assertThat(encoder.matches("strangers-password", account("boss").getPasswordHash())).isFalse();
    }

    @Test
    void anUnconfirmedUserWithTheAdminsNameBecomesAnAdminWhoCanLogIn() {
        repository.save(UserAccount.awaitingConfirmation("boss", encoder.encode("strangers-password"),
                "x@example.com"));

        start("boss", "first-password");

        assertThat(account("boss").isAwaitingConfirmation()).isFalse();
        assertThat(account("boss").getPendingEmail()).isNull();
    }

    @Test
    void changingTheAdminUsernameMakesTheOldAdminARegularUser() {
        start("old-boss", "password-1");
        start("new-boss", "password-2");

        assertThat(account("old-boss").getRole()).isEqualTo(Role.USER);
        assertThat(account("new-boss").getRole()).isEqualTo(Role.ADMIN);
    }
}
