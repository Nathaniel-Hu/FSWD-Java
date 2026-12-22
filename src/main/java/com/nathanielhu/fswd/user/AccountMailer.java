package com.nathanielhu.fswd.user;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.stereotype.Component;

import com.nathanielhu.fswd.i18n.SupportedLocales;

/**
 * Emails the links for confirming an email address and setting a new password, in the language the
 * visitor was using (the texts are in the message files, {@code email.*}). Without a mail
 * server (MAIL_HOST) the emails are printed in the log instead, so this can be tried during development.
 *
 * <p>Emails are sent in the background ({@code @Async}), so the page doesn't wait for the mail
 * server. That also keeps "forgot password" equally fast whether or not the account exists, which
 * would otherwise give away who has an account.
 */
@Component
public class AccountMailer {

    private static final Logger log = LoggerFactory.getLogger(AccountMailer.class);

    private final JavaMailSender mailSender;
    private final String mailHost;
    private final String from;
    private final String baseUrl;
    private final MessageSource messages;

    AccountMailer(JavaMailSender mailSender, @Value("${spring.mail.host}") String mailHost,
            @Value("${app.mail-from}") String from, @Value("${app.base-url}") String baseUrl,
            MessageSource messages) {
        this.messages = messages;
        this.mailSender = mailSender;
        this.mailHost = mailHost;
        this.from = from;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @Async
    public void sendConfirmationLink(EmailedLink link) {
        send(link, "email.confirm", url("/confirm-email", link), EmailConfirmationService.LIFETIME.toHours());
    }

    @Async
    public void sendPasswordLink(EmailedLink link) {
        send(link, "email.password", url("/new-password", link), PasswordLinkService.LIFETIME.toMinutes());
    }

    // The site's address comes from configuration, not from the request: an attacker can fake the
    // request's Host header, which would put a link to their own site in the email.
    private String url(String path, EmailedLink link) {
        return baseUrl + path + "?token=" + link.token();
    }

    // The email is in the language of the request that asked for it (see LocaleConfig). The subject and
    // text are the messages "<name>.subject" and "<name>.body"; the text can use the username, the link
    // and how long the link works.
    private void send(EmailedLink link, String name, String url, long lifetime) {
        Locale locale = SupportedLocales.current();
        String subject = messages.getMessage(name + ".subject", null, locale);
        String text = messages.getMessage(name + ".body", new Object[] { link.username(), url, lifetime }, locale);
        if (mailHost.isBlank()) {
            log.warn("MAIL_HOST isn't set, so this email to {} was not sent:\n{}", link.email(), text);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(link.email());
        message.setSubject(subject);
        message.setText(text);
        try {
            mailSender.send(message);
        } catch (MailException e) {
            log.error("Couldn't send the email '{}' to user '{}'", subject, link.username(), e);
        }
    }

    @Configuration
    @EnableAsync
    static class AsyncConfig {
    }
}
