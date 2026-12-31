package com.fitconnect.profile;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Refuses requests that did not come through the gateway, where the login limits are. It matters on hosts that
 * give every service a public address. Without a key it does nothing, because there the network keeps others out.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GatewayOnlyFilter extends OncePerRequestFilter {

    /** The header the gateway puts its key in. */
    public static final String HEADER = "X-Gateway-Key";

    private final byte[] key;

    public GatewayOnlyFilter(@Value("${app.gateway-key:}") String key) {
        this.key = key.getBytes(StandardCharsets.UTF_8);
    }

    /** The host's health check comes from outside the gateway and says nothing worth hiding. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return key.length == 0 || request.getRequestURI().equals("/actuator/health");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String sent = request.getHeader(HEADER);
        // Takes equally long for every wrong key, so the time does not help anyone guess it.
        if (sent == null || !MessageDigest.isEqual(key, sent.getBytes(StandardCharsets.UTF_8))) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            return;
        }
        chain.doFilter(request, response);
    }
}
