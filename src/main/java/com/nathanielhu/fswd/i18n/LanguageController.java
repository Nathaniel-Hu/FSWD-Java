package com.nathanielhu.fswd.i18n;

import java.util.Locale;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.LocaleResolver;

/**
 * The language button in the nav bar. It sends the language to switch to ({@code lang}) and the page
 * to come back to ({@code from}, with its query, so e.g. a Discover search is kept).
 */
@Controller
public class LanguageController {

    // A path on this site, and nothing that could mean another one: it has to start with exactly one "/",
    // and there are no backslashes (browsers treat them as slashes), spaces, control characters or
    // braces (Spring would read those as placeholders in a redirect)
    private static final Pattern LOCAL_PATH = Pattern.compile("/(?![/\\\\])[^\\s\\\\{}\\p{Cntrl}]*");

    private final LocaleResolver localeResolver;

    public LanguageController(LocaleResolver localeResolver) {
        this.localeResolver = localeResolver;
    }

    @PostMapping("/language")
    public String switchLanguage(@RequestParam String lang, @RequestParam(required = false) String from,
            HttpServletRequest request, HttpServletResponse response) {
        Locale locale = SupportedLocales.find(lang);
        if (locale != null) { // Anything else leaves the language as it was
            localeResolver.setLocale(request, response, locale);
        }
        boolean safe = from != null && LOCAL_PATH.matcher(from).matches();
        return "redirect:" + (safe ? from : "/");
    }
}
