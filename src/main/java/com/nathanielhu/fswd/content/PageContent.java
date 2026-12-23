package com.nathanielhu.fswd.content;

import java.util.List;
import java.util.Locale;

import com.nathanielhu.fswd.i18n.SupportedLocales;

/**
 * Content for one simple page (Projects, Blog, Resume, ...), read from that page's .yml file: the English text,
 * and the Traditional Chinese text under {@code zh-tw}. Pages show {@link #in} the visitor's language.
 */
public record PageContent(String pageTitle, String heading, String intro, Translation zhTw) {

    /** The same texts in another language. Any that are left out or empty are shown in English. */
    public record Translation(String pageTitle, String heading, String intro) {
    }

    public List<String> introParagraphs() {
        return Paragraphs.split(intro);
    }

    /** This page's content in the given language (English for any language the site doesn't have). */
    public PageContent in(Locale locale) {
        if (zhTw == null || !SupportedLocales.TRADITIONAL_CHINESE.equals(locale)) {
            return this;
        }
        return new PageContent(Paragraphs.orElse(zhTw.pageTitle(), pageTitle),
                Paragraphs.orElse(zhTw.heading(), heading), Paragraphs.orElse(zhTw.intro(), intro), null);
    }
}
