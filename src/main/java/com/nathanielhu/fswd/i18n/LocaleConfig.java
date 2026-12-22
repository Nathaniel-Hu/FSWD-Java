package com.nathanielhu.fswd.i18n;

import java.time.Duration;
import java.util.Locale;

import org.springframework.context.annotation.Bean;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.task.TaskDecorator;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.CookieLocaleResolver;

/**
 * Remembers the visitor's language in a cookie, so it works logged out too and lasts between visits.
 * Without the cookie it's English: the browser's Accept-Language header is deliberately not used,
 * so the site looks the same for everyone until they pick a language with the button in the nav bar.
 */
@Configuration
public class LocaleConfig {

    static final String COOKIE = "lang";

    /**
     * Background tasks (like sending an email, see AccountMailer) run on another thread, which doesn't know
     * the request's language. Spring Boot gives every task it runs the language of the thread that started it.
     */
    @Bean
    public TaskDecorator localeTaskDecorator() {
        return task -> {
            LocaleContext locale = LocaleContextHolder.getLocaleContext();
            return () -> {
                LocaleContext previous = LocaleContextHolder.getLocaleContext();
                LocaleContextHolder.setLocaleContext(locale);
                try {
                    task.run();
                } finally {
                    LocaleContextHolder.setLocaleContext(previous);
                }
            };
        };
    }

    // The bean has to be called "localeResolver" for Spring MVC to use it
    @Bean
    public LocaleResolver localeResolver() {
        var resolver = new CookieLocaleResolver(COOKIE) {
            // A cookie can say anything: only languages the site has text for count
            @Override
            protected Locale parseLocaleValue(String localeValue) {
                return SupportedLocales.of(localeValue);
            }
        };
        resolver.setDefaultLocale(SupportedLocales.ENGLISH);
        resolver.setCookieMaxAge(Duration.ofDays(365));
        resolver.setCookiePath("/");
        resolver.setCookieSameSite("Lax");
        return resolver;
    }
}
