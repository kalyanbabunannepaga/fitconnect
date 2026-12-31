package com.fitconnect;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Classes, bookings, payments, membership and the assistant. Accounts belong to the profile service. */
@SpringBootApplication
@EnableScheduling
public class FitConnectApplication {
    /** Starts the service. */
    public static void main(String[] args) {
        SpringApplication.run(FitConnectApplication.class, args);
    }
}
