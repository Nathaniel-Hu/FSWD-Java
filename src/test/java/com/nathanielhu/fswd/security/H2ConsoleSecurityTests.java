package com.nathanielhu.fswd.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

// The console is its own servlet (not a Spring controller), so MockMvc can't reach it.
// This test starts the real server on a random port and sends real HTTP requests instead.
// DevTools is off in tests, so the console is switched on here explicitly.
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "spring.h2.console.enabled=true")
class H2ConsoleSecurityTests {

    // Sends requests without following redirects, so the tests can see them
    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Test
    void visitorsAreSentToTheLoginPage() throws Exception {
        HttpResponse<String> response = send(request().build());

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location")).hasValueSatisfying(
                location -> assertThat(location).endsWith("/login"));
    }

    @Test
    void adminCanOpenTheConsoleAndItMayUseFramesFromThisSite() throws Exception {
        String login = Base64.getEncoder().encodeToString("test-admin:test-password".getBytes(StandardCharsets.UTF_8));
        HttpResponse<String> response = send(request().header("Authorization", "Basic " + login).build());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("<title>H2 Console</title>");
        assertThat(response.headers().firstValue("X-Frame-Options")).hasValue("SAMEORIGIN");
    }

    private HttpRequest.Builder request() {
        // Accept: text/html like a browser, so a missing login redirects instead of returning 401
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/h2-console/"))
                .header("Accept", "text/html");
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
