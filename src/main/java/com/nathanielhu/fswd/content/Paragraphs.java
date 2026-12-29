package com.nathanielhu.fswd.content;

import java.util.Arrays;
import java.util.List;

/**
 * Turns a block of text from a .yml file into paragraphs: blank lines separate
 * paragraphs, and single line breaks within a paragraph are joined with a space.
 * Also picks between a translated text and the English one.
 */
public final class Paragraphs {

    private Paragraphs() {
    }

    public static List<String> split(String text) {
        if (text == null) {
            return List.of();
        }
        return Arrays.stream(text.split("\\R\\s*\\R"))
                .map(paragraph -> paragraph.strip().replaceAll("\\s+", " "))
                .filter(paragraph -> !paragraph.isEmpty())
                .toList();
    }

    /** The text, or the fallback if the text is missing or blank (e.g. a translation that isn't written yet). */
    public static String orElse(String text, String fallback) {
        return (text == null || text.isBlank()) ? fallback : text;
    }
}
