package com.nathanielhu.fswd.user;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The account page's form for the user's optional profile. Fields left empty become null, which
 * the checks below accept. Each field has a "Make private" checkbox; browsers only send the ticked
 * ones, so a missing one means not private. The email has a checkbox here too, but is changed with EmailForm.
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
                message = "Enter a link to a GitHub profile, like github.com/your-name.") String githubUrl,
        Boolean firstNamePrivate,
        Boolean lastNamePrivate,
        Boolean locationPrivate,
        Boolean linkedinPrivate,
        Boolean githubPrivate,
        Boolean emailPrivate) {

    public ProfileForm {
        firstName = blankToNull(firstName);
        lastName = blankToNull(lastName);
        location = blankToNull(location);
        linkedinUrl = withHttps(blankToNull(linkedinUrl));
        githubUrl = withHttps(blankToNull(githubUrl));
        // Boolean, not boolean: Spring can't fill in a boolean when the checkbox wasn't sent
        firstNamePrivate = Boolean.TRUE.equals(firstNamePrivate);
        lastNamePrivate = Boolean.TRUE.equals(lastNamePrivate);
        locationPrivate = Boolean.TRUE.equals(locationPrivate);
        linkedinPrivate = Boolean.TRUE.equals(linkedinPrivate);
        githubPrivate = Boolean.TRUE.equals(githubPrivate);
        emailPrivate = Boolean.TRUE.equals(emailPrivate);
    }

    static ProfileForm of(UserAccount account) {
        return new ProfileForm(account.getFirstName(), account.getLastName(), account.getLocation(),
                account.getLinkedinUrl(), account.getGithubUrl(),
                account.isFirstNamePrivate(), account.isLastNamePrivate(), account.isLocationPrivate(),
                account.isLinkedinPrivate(), account.isGithubPrivate(), account.isEmailPrivate());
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
