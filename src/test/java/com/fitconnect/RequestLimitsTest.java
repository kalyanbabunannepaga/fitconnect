package com.fitconnect;

import com.fitconnect.auth.CurrentUser;
import com.fitconnect.common.ApiException;
import com.fitconnect.common.RateLimiter;
import com.fitconnect.demo.RaceController;
import com.fitconnect.demo.RaceService;
import com.fitconnect.support.SupportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;

/** What one person may do in a minute. */
class RequestLimitsTest {

    private static final int LIMIT = 20;

    @Test
    void oneMemberCannotKeepStartingRaces() {
        RaceController controller = new RaceController(mock(RaceService.class), new RateLimiter());
        assertLimited(() -> controller.race(token("1")));
    }

    /** The limit sits in the service, so the assistant cannot be used to get round it. */
    @Test
    void messagesToTheFrontDeskAreLimitedHoweverTheyAreSent() {
        SupportService support = new SupportService(mock(JdbcClient.class, RETURNS_DEEP_STUBS), null,
                new RateLimiter(), mock(ApplicationEventPublisher.class));
        assertLimited(() -> support.fromMember(new CurrentUser(1, "a@example.com", "Test", false), "hi"));
    }

    /** Twice the limit, because a new minute may begin in the middle of the test. */
    private static void assertLimited(Executable action) {
        ApiException refusal = assertThrows(ApiException.class, () -> {
            for (int i = 0; i < 2 * LIMIT + 1; i++) {
                action.execute();
            }
        });
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, refusal.status());
    }

    private static Jwt token(String subject) {
        return Jwt.withTokenValue("t").header("alg", "none").subject(subject).build();
    }
}
