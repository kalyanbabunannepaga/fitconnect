package com.fitconnect.profile;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Owns member accounts and logins. No other service reads its tables. */
@SpringBootApplication
public class ProfileApplication {
    /** Starts the service. */
    public static void main(String[] args) {
        SpringApplication.run(ProfileApplication.class, args);
    }
}
