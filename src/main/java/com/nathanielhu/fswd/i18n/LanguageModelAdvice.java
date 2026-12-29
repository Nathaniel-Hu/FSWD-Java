package com.nathanielhu.fswd.i18n;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpMethod;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Makes the address of the page being shown, with its query, available to every page as
 * {@code ${currentPath}}, so the language button can come back to exactly this page. It's null for pages
 * that answer a form (a POST), because those addresses can't be opened again; the nav bar then falls back
 * to the page's own address.
 */
@ControllerAdvice
public class LanguageModelAdvice {

    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        if (!HttpMethod.GET.matches(request.getMethod())) {
            return null;
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return request.getQueryString() == null ? path : path + "?" + request.getQueryString();
    }
}
