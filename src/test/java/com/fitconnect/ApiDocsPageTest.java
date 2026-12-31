package com.fitconnect;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** With API_DOCS=true the Swagger page has to work through the gateway, not only on this service's own address. */
// No relay here: this context stays cached and would take events meant for the Kafka test.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"API_DOCS=true", "app.outbox.poll-ms=3600000"})
class ApiDocsPageTest {

    @LocalServerPort int port;

    @Test
    void theShortAddressLeadsToThePageWithoutNamingThisService() throws Exception {
        HttpResponse<String> answer = get("/swagger-ui.html");

        assertThat(answer.statusCode()).isEqualTo(302);
        String page = answer.headers().firstValue("Location").orElseThrow();
        assertThat(page).startsWith("/swagger-ui/");
        assertThat(get(page).statusCode()).isEqualTo(200);
    }

    @Test
    void callsFromThePageGoToTheAddressInTheBrowser() throws Exception {
        HttpResponse<String> answer = get("/v3/api-docs");

        assertThat(answer.statusCode()).isEqualTo(200);
        assertThat(answer.body()).contains("\"servers\":[{\"url\":\"/\"}]").contains("/api/bookings");
    }

    /** A client that does not follow redirects, so the test sees where they lead. */
    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }
}
