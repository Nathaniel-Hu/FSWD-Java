package com.nathanielhu.fswd.scripture;

/**
 * The JSON the API sends back for a scripture. Kept separate from the {@link Scripture}
 * entity so the database layout can change without changing the API.
 */
public record ScriptureResponse(
        long id,
        String reference,
        String book,
        int chapter,
        int verseStart,
        Integer verseEnd,
        String text,
        String translation,
        String note) {

    static ScriptureResponse from(Scripture scripture) {
        return new ScriptureResponse(
                scripture.getId(),
                scripture.reference(),
                scripture.getBook(),
                scripture.getChapter(),
                scripture.getVerseStart(),
                scripture.getVerseEnd(),
                scripture.getText(),
                scripture.getTranslation(),
                scripture.getNote());
    }
}
