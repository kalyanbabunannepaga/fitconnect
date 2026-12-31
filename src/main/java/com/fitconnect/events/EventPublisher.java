package com.fitconnect.events;

/** The way an event leaves this service: through Kafka, or directly where there is no broker. */
public interface EventPublisher {
    /**
     * Delivers one event and returns only when it has arrived.
     *
     * @throws Exception if it could not be delivered, so the caller must try again
     */
    void publish(String type, String key, String payload) throws Exception;
}
