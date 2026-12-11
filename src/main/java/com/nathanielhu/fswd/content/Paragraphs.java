package com.nathanielhu.fswd.content;

import java.util.Arrays;
import java.util.List;

/**
 * Turns a block of text from a .yml file into paragraphs: blank lines separate
 * paragraphs, and single line breaks within a paragraph are joined with a space.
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
}
