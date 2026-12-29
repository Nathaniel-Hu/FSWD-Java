package com.nathanielhu.fswd.user;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.nathanielhu.fswd.i18n.SupportedLocales;

/**
 * The part of a user's profile that other people may see. Fields that are empty or marked
 * "Make private" are null, or an empty list for the tags. Pages that show profiles should use this
 * instead of UserAccount, so private fields never reach them. The two {@code ...Searchable} flags say whether other
 * people may find the user by searching for their username, and for their tags.
 *
 * <p>The name and location may also be in Traditional Chinese ({@code ...Zh}), private whenever the English field
 * is. Pages show {@link #nameIn} and {@link #locationIn} the viewer's language.
 */
public record PublicProfile(String username, String firstName, String lastName, String firstNameZh,
        String lastNameZh, String email, String location, String locationZh, String linkedinUrl, String githubUrl,
        List<String> tags, boolean usernameSearchable, boolean tagsSearchable) {

    static PublicProfile of(UserAccount account) {
        return new PublicProfile(account.getUsername(),
                account.isFirstNamePrivate() ? null : account.getFirstName(),
                account.isLastNamePrivate() ? null : account.getLastName(),
                account.isFirstNamePrivate() ? null : account.getFirstNameZh(),
                account.isLastNamePrivate() ? null : account.getLastNameZh(),
                account.isEmailPrivate() ? null : account.getEmail(),
                account.isLocationPrivate() ? null : account.getLocation(),
                account.isLocationPrivate() ? null : account.getLocationZh(),
                account.isLinkedinPrivate() ? null : account.getLinkedinUrl(),
                account.isGithubPrivate() ? null : account.getGithubUrl(),
                // A copy, read now: the account's own list is only readable inside a transaction
                account.isTagsPrivate() ? List.of() : List.copyOf(account.getTags()),
                account.isUsernameSearchable(), account.isTagsSearchable());
    }

    /**
     * Whether the search text (lower case) finds this person: in their username or in one of their tags,
     * unless they turned that off. Private tags are already left out of {@code tags}, so they're never found.
     */
    public boolean foundBy(String text) {
        return (usernameSearchable && username.toLowerCase(Locale.ROOT).contains(text))
                || (tagsSearchable && tags.stream().anyMatch(tag -> tag.toLowerCase(Locale.ROOT).contains(text)));
    }

    /** First and last name, or just the one that can be shown. Null if neither can. */
    public String name() {
        String name = Stream.of(firstName, lastName)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" "));
        return name.isEmpty() ? null : name;
    }

    /**
     * The name to show someone viewing the site in this language. In Traditional Chinese it's the Chinese name if
     * any of it can be shown, written the Chinese way: family name first, without a space (王 and 小明 make 王小明).
     * It isn't mixed with the English name, which is what's shown otherwise.
     */
    public String nameIn(Locale locale) {
        if (!isChinese(locale) || (firstNameZh == null && lastNameZh == null)) {
            return name();
        }
        return Stream.of(lastNameZh, firstNameZh).filter(Objects::nonNull).collect(Collectors.joining());
    }

    /** The location to show someone viewing the site in this language: the Chinese one in Chinese, if there is one. */
    public String locationIn(Locale locale) {
        return (isChinese(locale) && locationZh != null) ? locationZh : location;
    }

    private static boolean isChinese(Locale locale) {
        return SupportedLocales.TRADITIONAL_CHINESE.equals(locale);
    }

    /** Whether there's anything to show besides the username, in either language. */
    boolean hasDetails() {
        return name() != null || firstNameZh != null || lastNameZh != null || email != null || location != null
                || locationZh != null || linkedinUrl != null || githubUrl != null || !tags.isEmpty();
    }
}
