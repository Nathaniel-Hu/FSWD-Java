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
 *
 * <p>The messages are keys in the message files ({@code {key}}), so they're shown in the visitor's language.
 */
public record TagForm(
        @NotNull(message = "{validation.tag.required}")
        @Size(max = UserAccount.TAG_MAX, message = "{validation.maxLength}")
        @Pattern(regexp = "(?=.*[\\p{L}\\p{N}])[\\p{L}\\p{N} +#.&'-]*",
                message = "{validation.tag.chars}")
        String tag) {

    public TagForm {
        tag = (tag == null || tag.isBlank()) ? null : tag.strip().replaceAll("\\s+", " ");
    }
}
