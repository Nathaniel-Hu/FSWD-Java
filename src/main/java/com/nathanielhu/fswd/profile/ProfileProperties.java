package com.nathanielhu.fswd.profile;

import java.util.List;
import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.nathanielhu.fswd.content.Paragraphs;
import com.nathanielhu.fswd.i18n.SupportedLocales;

/**
 * Personal information displayed on the home page, bound from the {@code profile.*}
 * properties in {@code profile.yml}: the English text, and the Traditional Chinese text under {@code zh-tw}.
 * The contact details are the same in both. Pages get it {@link #in} the visitor's language (see ProfileModelAdvice).
 */
@ConfigurationProperties(prefix = "profile")
public record ProfileProperties(
        String pageTitle,
        String greeting,
        String about,
        String learnMore,
        Contact contact,
        Translation zhTw) {

    public ProfileProperties {
        about = (about == null) ? "" : about;
        learnMore = (learnMore == null) ? "" : learnMore;
        contact = (contact == null) ? new Contact(null, null) : contact;
    }

    /** The same texts in another language. Any that are left out or empty are shown in English. */
    public record Translation(String pageTitle, String greeting, String about, String learnMore) {
    }

    /** The profile in the given language (English for any language the site doesn't have). */
    public ProfileProperties in(Locale locale) {
        if (zhTw == null || !SupportedLocales.TRADITIONAL_CHINESE.equals(locale)) {
            return this;
        }
        return new ProfileProperties(Paragraphs.orElse(zhTw.pageTitle(), pageTitle),
                Paragraphs.orElse(zhTw.greeting(), greeting), Paragraphs.orElse(zhTw.about(), about),
                Paragraphs.orElse(zhTw.learnMore(), learnMore), contact, null);
    }

    /**
     * Splits the "about" text into paragraphs: blank lines separate paragraphs, and
     * single line breaks within a paragraph are joined with a space.
     */
    public List<String> aboutParagraphs() {
        return Paragraphs.split(about);
    }

    public record Contact(String email, List<Link> links) {

        public Contact {
            links = (links == null) ? List.of() : List.copyOf(links);
        }

        public boolean hasEmail() {
            return email != null && !email.isBlank();
        }
    }

    public record Link(String label, String icon, String url, String text) {

        public boolean hasIcon() {
            return icon != null && !icon.isBlank();
        }
    }
}
