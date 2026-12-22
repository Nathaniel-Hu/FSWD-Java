package com.nathanielhu.fswd.i18n;

import java.util.List;
import java.util.Locale;

import org.springframework.context.i18n.LocaleContextHolder;

/**
 * The languages the site can be shown in. English is the default and what's used for anything else, so a
 * missing, old or tampered language setting never leads to a language the site has no text for.
 * Each language needs its own {@code messages_<locale>.properties} (English is {@code messages.properties}).
 */
public final class SupportedLocales {

    public static final Locale ENGLISH = Locale.ENGLISH;
    /** Traditional Chinese, as written in Taiwan. */
    public static final Locale TRADITIONAL_CHINESE = Locale.forLanguageTag("zh-TW");

    private static final List<Locale> ALL = List.of(ENGLISH, TRADITIONAL_CHINESE);

    private SupportedLocales() {
    }

    /** The supported language with this tag, e.g. {@code zh-TW} (or {@code zh_TW}); English if there isn't one. */
    public static Locale of(String tag) {
        return find(tag) == null ? ENGLISH : find(tag);
    }

    /**
     * The language of the request being handled, or of the one that started this background task (see
     * LocaleConfig); English outside a request. Texts made outside a page, like emails, use this.
     */
    public static Locale current() {
        return of(LocaleContextHolder.getLocale().toLanguageTag());
    }

    /** Like {@link #of}, but null if the tag isn't one of the supported languages. */
    public static Locale find(String tag) {
        if (tag == null) {
            return null;
        }
        Locale wanted = Locale.forLanguageTag(tag.strip().replace('_', '-'));
        return ALL.stream().filter(locale -> locale.equals(wanted)).findFirst().orElse(null);
    }
}
