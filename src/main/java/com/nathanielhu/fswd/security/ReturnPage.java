package com.nathanielhu.fswd.security;

import java.io.IOException;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;

import com.nathanielhu.fswd.user.ConfirmEmailController;

/**
 * Sends the user back to the page they logged in or out from. The nav bar passes the current page
 * in the {@code from} parameter, e.g. {@code /login?from=/blog}; without one it's the Scripture page.
 *
 * <p>Only the paths listed here are accepted, so add new public pages to the list (not ones that
 * need a login: logging out there would lead straight to the login page). Redirecting to
 * whatever the parameter says would let a link like {@code /login?from=https://evil.example}
 * send the user to another site.
 */
final class ReturnPage {

    private static final String PARAMETER = "from";
    private static final String DEFAULT = "/scripture";
    private static final Set<String> ALLOWED = Set.of("/", "/projects", "/blog", "/resume", "/scripture");

    private ReturnPage() {
    }

    static String of(HttpServletRequest request) {
        return isGiven(request) ? request.getParameter(PARAMETER) : DEFAULT;
    }

    private static boolean isGiven(HttpServletRequest request) {
        String from = request.getParameter(PARAMETER);
        return from != null && ALLOWED.contains(from);
    }

    /**
     * After a wrong login: back to the form with an error, still remembering the page. If the login
     * was right but the email isn't confirmed yet: to the page that can send the link again.
     */
    static void loginFailed(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        if (exception instanceof DisabledException) {
            request.getSession().setAttribute(ConfirmEmailController.UNCONFIRMED_USERNAME,
                    request.getParameter("username"));
            new DefaultRedirectStrategy().sendRedirect(request, response, "/check-email");
            return;
        }
        String url = "/login?error" + (isGiven(request) ? "&" + PARAMETER + "=" + of(request) : "");
        new DefaultRedirectStrategy().sendRedirect(request, response, url);
    }

    /**
     * After a correct login: to the {@code from} page if given. Otherwise to the page that
     * needed the login (like the H2 console), or the default page if none did.
     */
    static class LoginSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

        LoginSuccessHandler() {
            // Makes "from" win over a page remembered from earlier
            setTargetUrlParameter(PARAMETER);
        }

        @Override
        protected String determineTargetUrl(HttpServletRequest request, HttpServletResponse response) {
            return ReturnPage.of(request);
        }
    }
}
