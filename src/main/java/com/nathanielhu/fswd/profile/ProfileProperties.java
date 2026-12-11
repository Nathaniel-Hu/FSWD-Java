package com.nathanielhu.fswd.profile;

import java.util.Arrays;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Personal information displayed on the home page, bound from the {@code profile.*}
 * properties in {@code profile.yml}.
 */
@ConfigurationProperties(prefix = "profile")
public record ProfileProperties(
        String pageTitle,
        String greeting,
        String about,
        Contact contact) {

    public ProfileProperties {
        about = (about == null) ? "" : about;
        contact = (contact == null) ? new Contact(null, null) : contact;
    }

    /**
     * Splits the "about" text into paragraphs: blank lines separate paragraphs, and
     * single line breaks within a paragraph are joined with a space.
     */
    public List<String> aboutParagraphs() {
        return Arrays.stream(about.split("\\R\\s*\\R"))
                .map(paragraph -> paragraph.strip().replaceAll("\\s+", " "))
                .filter(paragraph -> !paragraph.isEmpty())
                .toList();
    }

    public record Contact(String email, List<Link> links) {

        public Contact {
            links = (links == null) ? List.of() : List.copyOf(links);
        }

        public boolean hasEmail() {
            return email != null && !email.isBlank();
        }
    }

    public record Link(String label, String url, String text) {
    }
}
