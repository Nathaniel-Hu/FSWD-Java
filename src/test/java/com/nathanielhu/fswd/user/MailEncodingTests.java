package com.nathanielhu.fswd.user;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.mail.internet.MimeMessage;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.MessageSource;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMailMessage;

import com.nathanielhu.fswd.i18n.SupportedLocales;

/**
 * Chinese emails survive the trip to the mail server. The other email tests replace the mail sender, so this one
 * uses the real one to build an email the way it's sent (without sending it) and checks it's encoded as UTF-8.
 */
@SpringBootTest(properties = { "spring.mail.host=mail.example", "app.mail-from=site@example.com" })
class MailEncodingTests {

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private MessageSource messages;

    @Test
    void chineseEmailsAreEncodedAsUtf8() throws Exception {
        String subject = messages.getMessage("email.password.subject", null, SupportedLocales.TRADITIONAL_CHINESE);
        String text = messages.getMessage("email.password.body",
                new Object[] { "alice", "https://site.example/new-password?token=x", 30 },
                SupportedLocales.TRADITIONAL_CHINESE);
        var email = new SimpleMailMessage();
        email.setFrom("site@example.com");
        email.setTo("alice@example.com");
        email.setSubject(subject);
        email.setText(text);

        // What JavaMailSender.send(SimpleMailMessage) does before it connects to the server
        MimeMessage mime = mailSender.createMimeMessage();
        email.copyTo(new MimeMailMessage(mime));
        mime.saveChanges();

        assertThat(mime.getContentType()).containsIgnoringCase("charset=UTF-8");
        assertThat(mime.getHeader("Subject")[0]).startsWithIgnoringCase("=?UTF-8?");
        assertThat(mime.getSubject()).isEqualTo("設定新密碼");
        assertThat((String) mime.getContent()).startsWith("alice 您好，").contains("30 分鐘後失效");
    }
}
