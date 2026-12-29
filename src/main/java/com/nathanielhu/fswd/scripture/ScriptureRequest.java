package com.nathanielhu.fswd.scripture;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * The JSON body for adding a scripture ({@code POST /api/scriptures}) or replacing one
 * ({@code PUT /api/scriptures/{id}}). The annotations are checked before the request reaches
 * the controller; a failed check returns 400, with messages in the visitor's language (the {@code validation.*}
 * messages).
 *
 * <p>An edit replaces the whole scripture, so a PUT must send every field: one left out
 * (like the note) is saved as empty.
 *
 * <pre>
 * { "book": "John", "chapter": 3, "verseStart": 16, "verseEnd": 17,
 *   "text": "For God so loved the world...", "translation": "KJV", "note": "optional" }
 * </pre>
 */
public record ScriptureRequest(
        @NotBlank(message = "{validation.blank}")
        @Size(max = Scripture.BOOK_MAX, message = "{validation.maxLength}") String book,
        @NotNull(message = "{validation.number}") @Positive(message = "{validation.positive}") Integer chapter,
        @NotNull(message = "{validation.number}") @Positive(message = "{validation.positive}") Integer verseStart,
        @Positive(message = "{validation.positive}") Integer verseEnd,
        @NotBlank(message = "{validation.blank}")
        @Size(max = Scripture.TEXT_MAX, message = "{validation.maxLength}") String text,
        @Size(max = Scripture.TRANSLATION_MAX, message = "{validation.maxLength}") String translation,
        @Size(max = Scripture.NOTE_MAX, message = "{validation.maxLength}") String note) {

    /** Reported as the field "verseRangeValid" when verseEnd comes before verseStart. */
    @AssertTrue(message = "{validation.verseOrder}")
    public boolean isVerseRangeValid() {
        return verseStart == null || verseEnd == null || verseEnd >= verseStart;
    }

    Scripture toEntity() {
        return new Scripture(book.strip(), chapter, verseStart, verseEnd, text.strip(),
                blankToNull(translation), blankToNull(note));
    }

    /** Copies these values onto an existing scripture, cleaned up the same way as toEntity(). */
    void applyTo(Scripture scripture) {
        scripture.update(book.strip(), chapter, verseStart, verseEnd, text.strip(),
                blankToNull(translation), blankToNull(note));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.strip();
    }
}
