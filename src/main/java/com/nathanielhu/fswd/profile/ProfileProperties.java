package com.nathanielhu.fswd.profile;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.nathanielhu.fswd.content.Paragraphs;

/**
 * Personal information displayed on the home page, bound from the {@code profile.*}
 * properties in {@code profile.yml}.
 */
@ConfigurationProperties(prefix = "profile")
public record ProfileProperties(
        String pageTitle,
        String greeting,
        String about,
        String learnMore,
        Contact contact) {

    public ProfileProperties {
        about = (about == null) ? "" : about;
        learnMore = (learnMore == null) ? "" : learnMore;
        contact = (contact == null) ? new Contact(null, null) : contact;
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
