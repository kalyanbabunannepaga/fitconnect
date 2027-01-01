package com.fitconnect;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.support.SupportService;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Over real HTTP, because the parts that can go wrong are the open connection and its end. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.outbox.poll-ms=3600000", "app.jwt-secret=" + LiveUpdatesTest.SECRET})
class LiveUpdatesTest {

    static final String SECRET = "test-only-secret-that-is-long-enough-123";
    private static final Duration LONG = Duration.ofMinutes(5);

    @LocalServerPort int port;
    @Autowired SupportService support;

    private final HttpClient http = HttpClient.newHttpClient();
    private final CurrentUser member = person("Member", false);
    private final CurrentUser stranger = person("Stranger", false);
    private final CurrentUser admin = person("Admin", true);

    @AfterEach
    void closeStreams() {
        http.shutdownNow();
    }

    @Test
    void aChangeReachesItsOwnerAndTheAdminOnly() throws Exception {
        Listener owner = listen(member, LONG);
        Listener desk = listen(admin, LONG);
        Listener other = listen(stranger, LONG);

        support.fromMember(member, "Is the pool open?");

        assertThat(owner.changes.poll(5, TimeUnit.SECONDS)).isEqualTo("data:changed");
        assertThat(desk.changes.poll(5, TimeUnit.SECONDS)).isEqualTo("data:changed");
        assertThat(other.changes.poll(1, TimeUnit.SECONDS)).isNull();
    }

    @Test
    void anAnswerFromTheDeskWaitsForTheMember() throws Exception {
        Listener owner = listen(member, LONG);

        support.fromAdmin(member.id(), member.name(), member.email(), "Yes, from 6 am.");

        assertThat(owner.changes.poll(5, TimeUnit.SECONDS)).isEqualTo("data:changed");
        assertThat(support.waitingFor(member.id())).extracting("body").containsExactly("Yes, from 6 am.");
    }

    @Test
    void theStreamEndsWithTheLogin() throws Exception {
        Listener listener = listen(member, Duration.ofSeconds(3));
        assertThat(listener.ended.await(1, TimeUnit.SECONDS)).isFalse();
        assertThat(listener.ended.await(10, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void aSixthStreamIsRefusedUntilOneCloses() throws Exception {
        for (int i = 0; i < 4; i++) {
            listen(member, LONG);
        }
        Listener last = listen(member, Duration.ofSeconds(3));

        assertThat(request(member, LONG).statusCode()).isEqualTo(429);

        assertThat(last.ended.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(request(member, LONG).statusCode()).isEqualTo(200);
    }

    @Test
    void aStreamNeedsALogin() throws Exception {
        HttpRequest noToken = HttpRequest.newBuilder(uri()).build();
        assertThat(http.send(noToken, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
        // Clocks may differ a little, so a token just past its end is still read; the stream must refuse it.
        assertThat(request(member, Duration.ofSeconds(-5)).statusCode()).isEqualTo(401);
    }

    /** Reads one stream in the background. */
    private static final class Listener {
        private final BlockingQueue<String> changes = new LinkedBlockingQueue<>();
        private final CountDownLatch ended = new CountDownLatch(1);

        private Listener(Stream<String> lines) {
            Thread.startVirtualThread(() -> {
                try {
                    lines.filter(line -> line.startsWith("data:")).forEach(changes::add);
                } catch (UncheckedIOException e) {
                    // the test is over and closed the connection
                } finally {
                    ended.countDown();
                }
            });
        }
    }

    private Listener listen(CurrentUser user, Duration life) throws IOException, InterruptedException {
        HttpResponse<Stream<String>> response = request(user, life);
        assertThat(response.statusCode()).isEqualTo(200);
        return new Listener(response.body());
    }

    private HttpResponse<Stream<String>> request(CurrentUser user, Duration life)
            throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri()).header("Accept", "text/event-stream")
                .header("Authorization", "Bearer " + token(user, life)).build(), HttpResponse.BodyHandlers.ofLines());
    }

    private URI uri() {
        return URI.create("http://localhost:" + port + "/api/updates");
    }

    private static String token(CurrentUser user, Duration life) {
        Instant ends = Instant.now().plus(life);
        var key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(Long.toString(user.id()))
                .claim("email", user.email()).claim("name", user.name())
                .claim("role", user.admin() ? "ADMIN" : "MEMBER")
                .issuedAt(ends.minus(Duration.ofMinutes(15))).expiresAt(ends).build();
        return new NimbusJwtEncoder(new ImmutableSecret<>(key))
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private static CurrentUser person(String name, boolean admin) {
        return new CurrentUser(ThreadLocalRandom.current().nextLong(1_000_000, Long.MAX_VALUE),
                UUID.randomUUID() + "@example.com", name, admin);
    }
}
