package com.fitconnect;

import com.fitconnect.auth.GatewayOnlyFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Where a service has a public address, going round the gateway must not work. */
class GatewayOnlyFilterTest {

    private static final String KEY = "test-only-gateway-key";

    @Test
    void onlyTheRightKeyIsLetIn() throws Exception {
        assertEquals(200, answer(KEY, "/api/auth/login", KEY));
        assertEquals(403, answer(KEY, "/api/auth/login", "wrong"));
        assertEquals(403, answer(KEY, "/api/auth/login", null));
    }

    @Test
    void theHealthCheckNeedsNoKey() throws Exception {
        assertEquals(200, answer(KEY, "/actuator/health", null));
        assertEquals(403, answer(KEY, "/actuator/health/../env", null));
    }

    @Test
    void withoutAKeyNothingIsRefused() throws Exception {
        assertEquals(200, answer("", "/api/auth/login", null));
    }

    private static int answer(String key, String path, String sent) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        if (sent != null) {
            request.addHeader(GatewayOnlyFilter.HEADER, sent);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        new GatewayOnlyFilter(key).doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }
}
