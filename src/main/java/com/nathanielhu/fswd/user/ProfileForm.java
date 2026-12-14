package com.nathanielhu.fswd.user;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The account page's form for the user's optional profile. Fields left empty become null, which
 * the checks below accept.
 *
 * <p>The links must go to a LinkedIn or GitHub profile. That also keeps out harmful ones like
 * {@code javascript:...}, so they're safe to show as links.
 */
public record ProfileForm(
        @Size(max = UserAccount.NAME_MAX, message = "Use at most {max} characters.") String firstName,
        @Size(max = UserAccount.NAME_MAX, message = "Use at most {max} characters.") String lastName,
        @Size(max = UserAccount.LOCATION_MAX, message = "Use at most {max} characters.") String location,
        @Size(max = UserAccount.LINK_MAX, message = "Use at most {max} characters.")
        @Pattern(regexp = "(?i)https://(?:[a-z]+\\.)?linkedin\\.com/in/[^\\s/?#]+(?:[/?#]\\S*)?",
                message = "Enter a link to a LinkedIn profile, like linkedin.com/in/your-name.") String linkedinUrl,
        @Size(max = UserAccount.LINK_MAX, message = "Use at most {max} characters.")
        @Pattern(regexp = "(?i)https://(?:www\\.)?github\\.com/[a-z0-9\\-]+/?(?:[?#]\\S*)?",
                message = "Enter a link to a GitHub profile, like github.com/your-name.") String githubUrl) {

    public ProfileForm {
        firstName = blankToNull(firstName);
        lastName = blankToNull(lastName);
        location = blankToNull(location);
        linkedinUrl = withHttps(blankToNull(linkedinUrl));
        githubUrl = withHttps(blankToNull(githubUrl));
    }

    static ProfileForm of(UserAccount account) {
        return new ProfileForm(account.getFirstName(), account.getLastName(), account.getLocation(),
                account.getLinkedinUrl(), account.getGithubUrl());
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.strip();
    }

    // So "github.com/name" and "http://github.com/name" work too. Anything else is left as typed.
    private static String withHttps(String link) {
        return (link == null) ? null
                : link.replaceFirst("(?i)^(?:http://)?(?=(?:[a-z]+\\.)?(?:linkedin|github)\\.com/)", "https://");
    }
}
