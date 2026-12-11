package com.nathanielhu.fswd.content;

import java.util.List;

/**
 * Content for one simple page (Projects, Blog, Resume), read from that page's .yml file.
 */
public record PageContent(String pageTitle, String heading, String intro) {

    public List<String> introParagraphs() {
        return Paragraphs.split(intro);
    }
}
