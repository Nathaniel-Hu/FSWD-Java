package com.nathanielhu.fswd.user;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The part of a user's profile that other people may see. Fields that are empty or marked
 * "Make private" are null, or an empty list for the tags. Pages that show profiles should use this
 * instead of UserAccount, so private fields never reach them. {@code searchable} is whether other people
 * may find the user by searching for their username.
 */
public record PublicProfile(String username, String firstName, String lastName, String email,
        String location, String linkedinUrl, String githubUrl, List<String> tags,
        boolean searchable) {

    static PublicProfile of(UserAccount account) {
        return new PublicProfile(account.getUsername(),
                account.isFirstNamePrivate() ? null : account.getFirstName(),
                account.isLastNamePrivate() ? null : account.getLastName(),
                account.isEmailPrivate() ? null : account.getEmail(),
                account.isLocationPrivate() ? null : account.getLocation(),
                account.isLinkedinPrivate() ? null : account.getLinkedinUrl(),
                account.isGithubPrivate() ? null : account.getGithubUrl(),
                // A copy, read now: the account's own list is only readable inside a transaction
                account.isTagsPrivate() ? List.of() : List.copyOf(account.getTags()),
                account.isSearchable());
    }

    /** First and last name, or just the one that can be shown. Null if neither can. */
    public String name() {
        String name = Stream.of(firstName, lastName)
                .filter(part -> part != null)
                .collect(Collectors.joining(" "));
        return name.isEmpty() ? null : name;
    }

    /** Whether there's anything to show besides the username. */
    boolean hasDetails() {
        return name() != null || email != null || location != null || linkedinUrl != null || githubUrl != null
                || !tags.isEmpty();
    }
}
