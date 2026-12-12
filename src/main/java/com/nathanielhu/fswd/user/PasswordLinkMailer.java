package com.nathanielhu.fswd.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.stereotype.Component;

/**
 * Emails the links for setting a new password. Without a mail server (MAIL_HOST) the email is
 * printed in the log instead, so the feature can be tried during development.
 */
@Component
public class PasswordLinkMailer {

    private static final Logger log = LoggerFactory.getLogger(PasswordLinkMailer.class);

    private final JavaMailSender mailSender;
    private final String mailHost;
    private final String from;
    private final String baseUrl;

    PasswordLinkMailer(JavaMailSender mailSender, @Value("${spring.mail.host}") String mailHost,
            @Value("${app.mail-from}") String from, @Value("${app.base-url}") String baseUrl) {
        this.mailSender = mailSender;
        this.mailHost = mailHost;
        this.from = from;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    /**
     * Sends in the background ({@code @Async}), so the page doesn't wait for the mail server.
     * That also keeps "forgot password" equally fast whether or not the account exists, which
     * would otherwise give away who has an account.
     */
    @Async
    public void send(PasswordLink link) {
        // The address comes from configuration, not from the request: an attacker can fake the
        // request's Host header, which would put a link to their own site in the email.
        String url = baseUrl + "/new-password?token=" + link.token();
        String text = """
                Hi %s,

                Use this link to set a new password for your account:

                %s

                The link works once and expires in %d minutes. If you didn't ask for it, you can \
                ignore this email: your password stays the same.
                """.formatted(link.username(), url, PasswordLinkService.LIFETIME.toMinutes());

        if (mailHost.isBlank()) {
            log.warn("MAIL_HOST isn't set, so this email to {} was not sent:\n{}", link.email(), text);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(link.email());
        message.setSubject("Set a new password");
        message.setText(text);
        try {
            mailSender.send(message);
        } catch (MailException e) {
            log.error("Couldn't send the password email to user '{}'", link.username(), e);
        }
    }

    @Configuration
    @EnableAsync
    static class AsyncConfig {
    }
}
