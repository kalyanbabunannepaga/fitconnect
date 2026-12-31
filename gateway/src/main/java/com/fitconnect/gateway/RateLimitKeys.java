package com.fitconnect.gateway;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.security.Principal;

/** Decides whose allowance a request counts against. */
@Configuration
public class RateLimitKeys {

    /** Logged-in members are counted per account, visitors per network address. */
    @Bean
    @Primary
    KeyResolver userKey() {
        return exchange -> exchange.getPrincipal()
                .map(Principal::getName)
                .map(name -> "user:" + name)
                .switchIfEmpty(Mono.fromSupplier(() -> "ip:" + address(exchange)));
    }

    /** For log-in and sign-up, where there is no account yet. */
    @Bean
    KeyResolver loginKey() {
        return exchange -> Mono.just("login:" + address(exchange));
    }

    private static String address(ServerWebExchange exchange) {
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        return remote == null ? "unknown" : remote.getAddress().getHostAddress();
    }
}
