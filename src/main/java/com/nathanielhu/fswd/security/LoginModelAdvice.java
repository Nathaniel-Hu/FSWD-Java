package com.nathanielhu.fswd.security;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Makes the logged-in user's name available to every page as {@code ${username}} (null when
 * logged out), so the nav bar can show the login status.
 */
@ControllerAdvice
public class LoginModelAdvice {

    @ModelAttribute("username")
    public String username(HttpServletRequest request) {
        return request.getRemoteUser();
    }
}
