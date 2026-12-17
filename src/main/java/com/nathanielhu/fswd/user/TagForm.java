package com.nathanielhu.fswd.user;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The account page's form for adding or changing one tag. A tag can be more than one word: spaces
 * around it are removed and spaces inside it are cut down to one, so " Spring   Boot " is saved as
 * "Spring Boot". A tag left empty becomes null, which the checks below refuse.
 *
 * <p>Besides letters and numbers, the few characters in names like C++, C#, .NET, R&amp;D or
 * O'Reilly are allowed. Pages escape tags when showing them, so none of these can do harm.
 */
public record TagForm(
        @NotNull(message = "Enter a tag.")
        @Size(max = UserAccount.TAG_MAX, message = "Use at most {max} characters.")
        @Pattern(regexp = "(?=.*[\\p{L}\\p{N}])[\\p{L}\\p{N} +#.&'-]*",
                message = "Use letters, numbers, spaces and + # . & ' - only, with at least one letter or number.")
        String tag) {

    public TagForm {
        tag = (tag == null || tag.isBlank()) ? null : tag.strip().replaceAll("\\s+", " ");
    }
}
