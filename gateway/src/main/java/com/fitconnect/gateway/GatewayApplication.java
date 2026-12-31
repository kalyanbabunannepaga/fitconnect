package com.fitconnect.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** The single entry point. Every request passes through here before reaching a service. */
@SpringBootApplication
public class GatewayApplication {
    /** Starts the service. */
    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
