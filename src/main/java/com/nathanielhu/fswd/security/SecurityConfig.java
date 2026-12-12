package com.nathanielhu.fswd.security;

import static org.springframework.security.config.Customizer.withDefaults;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Who can do what. Every page and every GET request is public. Any other request to
 * the API (adding, editing or deleting a scripture or blog post) needs the admin login, which
 * can be given two ways:
 *
 * <ul>
 *   <li><b>In the browser:</b> log in at {@code /login}. The Scripture and Blog pages then
 *       show their admin forms and buttons, which call the API using the login session (a cookie).</li>
 *   <li><b>From scripts or curl:</b> send the login with each request using HTTP Basic auth,
 *       e.g. {@code curl -u admin:password ...}.</li>
 * </ul>
 *
 * <p>The H2 database console at {@code /h2-console} (development only) also needs the admin
 * login; visiting it while logged out sends you to the login page first.
 *
 * <p>The admin user comes from {@code spring.security.user.*} in application.properties:
 * set the ADMIN_PASSWORD environment variable, or Spring Boot generates a random
 * password and prints it in the log at startup.
 */
@Configuration
public class SecurityConfig {

    private static final RequestMatcher API = PathPatternRequestMatcher.withDefaults().matcher("/api/**");

    // H2's database console (development only; see spring-boot-h2console in pom.xml).
    // Must match spring.h2.console.path, which defaults to /h2-console.
    private static final RequestMatcher H2_CONSOLE = PathPatternRequestMatcher.withDefaults().matcher("/h2-console/**");

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        // The console can read and change anything in the database, so admin only
                        .requestMatchers(H2_CONSOLE).hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/**").permitAll()
                        .requestMatchers(API).hasRole("ADMIN")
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
                .httpBasic(withDefaults())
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
