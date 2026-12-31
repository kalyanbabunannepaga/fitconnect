package com.fitconnect.events;

import org.springframework.context.annotation.Profile;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/** Sends events to Kafka. Used wherever a broker is available. */
@Component
@Profile("kafka")
public class KafkaEventPublisher implements EventPublisher {

    /** The topic every booking and membership event goes to. */
    public static final String TOPIC = "booking-events";

    private static final int TIMEOUT_SECONDS = 10;

    private final KafkaTemplate<String, String> kafka;

    public KafkaEventPublisher(KafkaTemplate<String, String> kafka) {
        this.kafka = kafka;
    }

    @Override
    public void publish(String type, String key, String payload) throws Exception {
        // Wait for the broker to confirm before the event is marked as sent.
        kafka.send(TOPIC, key, payload).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
}
