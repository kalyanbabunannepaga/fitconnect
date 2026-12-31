package com.fitconnect;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/** A public server must not describe its API to strangers. */
// No relay here: this context stays cached and would take events meant for the Kafka test.
@SpringBootTest(properties = "app.outbox.poll-ms=3600000")
class ApiDocsTest {

    @Autowired Environment environment;

    @Test
    void apiDocsAreOffByDefault() {
        assertThat(environment.getProperty("springdoc.api-docs.enabled", Boolean.class)).isFalse();
        assertThat(environment.getProperty("springdoc.swagger-ui.enabled", Boolean.class)).isFalse();
    }
}
