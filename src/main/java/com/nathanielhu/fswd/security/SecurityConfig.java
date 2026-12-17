package com.nathanielhu.fswd.security;

import java.io.IOException;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.security.web.session.SessionInformationExpiredEvent;
import org.springframework.security.web.util.matcher.RequestMatcher;

import com.nathanielhu.fswd.limits.AttemptLimits;

/**
 * Who can do what. Every page is public except Discover and My Account, and so is every GET
 * request to the API. Any logged-in user can comment on blog posts and delete their own
 * comments. Any other request to the API (adding, editing or
 * deleting a scripture or blog post) needs the admin login. A login can be given two ways:
 *
 * <ul>
 *   <li><b>In the browser:</b> log in at {@code /login}. The Scripture and Blog pages then
 *       show the forms and buttons that user may use, which call the API using the login session (a cookie).</li>
 *   <li><b>From scripts or curl:</b> send the login with each request using HTTP Basic auth,
 *       e.g. {@code curl -u admin:password ...}.</li>
 * </ul>
 *
 * <p>The H2 database console at {@code /h2-console} (development only) also needs the admin
 * login; visiting it while logged out sends you to the login page first.
 *
 * <p>Users are stored in the database with hashed passwords (see UserAccountService). People
 * create their own accounts at {@code /signup} and must confirm their email before logging in;
 * the admin account comes from {@code admin.*} in application.properties (see AdminAccountSetup).
 */
@Configuration
public class SecurityConfig {

    private static final RequestMatcher API = PathPatternRequestMatcher.withDefaults().matcher("/api/**");

    // H2's database console (development only; see spring-boot-h2console in pom.xml).
    // Must match spring.h2.console.path, which defaults to /h2-console.
    private static final RequestMatcher H2_CONSOLE = PathPatternRequestMatcher.withDefaults().matcher("/h2-console/**");

    /**
     * Hashes passwords with bcrypt, which is slow on purpose and adds a random salt to each one,
     * so a leaked database doesn't reveal the passwords. Each hash is stored with its algorithm's
     * name, so a future algorithm can be used for new passwords while old ones keep working.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    AuthenticationProvider authenticationProvider(UserDetailsService users, PasswordEncoder passwordEncoder,
            AttemptLimits limits) {
        return new LoginProvider(users, passwordEncoder, limits.wrongPasswords());
    }

    // A failed or missing Basic login gets the standard 401, or a 429 ("Too Many Requests") with the
    // number of seconds to wait. (The login page shows its own message; see PageController.)
    private static AuthenticationEntryPoint basicAuthEntryPoint() {
        BasicAuthenticationEntryPoint standard = new BasicAuthenticationEntryPoint();
        standard.setRealmName("Realm");
        return (request, response, exception) -> {
            if (exception instanceof TooManyAttemptsException tooMany) {
                response.setHeader("Retry-After", String.valueOf(tooMany.waitTime().toSeconds() + 1));
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            } else {
                standard.commence(request, response, exception);
            }
        };
    }

    /** Keeps track of who is logged in where, so a password change can end those sessions (see PasswordLinkService). */
    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    /** Tells the registry when a session ends by itself, so it doesn't keep growing. */
    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    // The next request from a browser whose session was ended by a password change
    private static void sessionEnded(SessionInformationExpiredEvent event) throws IOException {
        if (API.matches(event.getRequest())) {
            event.getResponse().setStatus(HttpStatus.UNAUTHORIZED.value());
        } else {
            new DefaultRedirectStrategy().sendRedirect(event.getRequest(), event.getResponse(), "/login?sessionEnded");
        }
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SessionRegistry sessionRegistry) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        // The console can read and change anything in the database, so admin only
                        .requestMatchers(H2_CONSOLE).hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/**").permitAll()
                        // The first matching rule wins, so these must come before the admin-only rule.
                        // CommentService checks that users only delete their own comments.
                        .requestMatchers(HttpMethod.POST, "/api/posts/*/comments").authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/posts/*/comments/*").authenticated()
                        .requestMatchers(API).hasRole("ADMIN")
                        .requestMatchers("/account/**", "/discover/**").authenticated()
                        .anyRequest().permitAll())
                // The console is built from HTML frames. Allow frames from this site only
                // (the default, DENY, would show a blank console); other sites still can't frame it.
                .headers(headers -> headers.frameOptions(frames -> frames.sameOrigin()))
                .formLogin(login -> login
                        .loginPage("/login")
                        // Both remember which page the user was on (see ReturnPage)
                        .successHandler(new ReturnPage.LoginSuccessHandler())
                        .failureHandler(ReturnPage::loginFailed))
                .logout(logout -> logout.logoutSuccessHandler((request, response, authentication) ->
                        new DefaultRedirectStrategy().sendRedirect(request, response, ReturnPage.of(request))))
                .httpBasic(basic -> basic.authenticationEntryPoint(basicAuthEntryPoint()))
                .sessionManagement(session -> session
                        .maximumSessions(-1) // No limit: this is only here to use the registry
                        .sessionRegistry(sessionRegistry)
                        .expiredSessionStrategy(SecurityConfig::sessionEnded))
                // An API request without a login gets a plain 401. (The default would add a
                // "WWW-Authenticate: Basic" header, which makes browsers pop up their own login box.)
                .exceptionHandling(errors -> errors
                        .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), API))
                // CSRF protection stops other websites from using your login cookie to send requests.
                // The page's JavaScript includes the CSRF token, so browser requests are checked.
                // Requests that carry their own Authorization header (curl -u) don't use the cookie,
                // so they skip the check. That's safe because the API never asks the browser to
                // remember Basic credentials (see the 401 handling above).
                // The H2 console's own forms don't include Spring's CSRF token, so it skips the check
                // too. It's still admin-only, and it protects itself with its own per-login session id.
                .csrf(csrf -> csrf
                        .ignoringRequestMatchers(request -> request.getHeader("Authorization") != null)
                        .ignoringRequestMatchers(H2_CONSOLE));
        return http.build();
    }
}
