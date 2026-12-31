package com.fitconnect;

import com.fitconnect.booking.Booking;
import com.fitconnect.booking.BookingService;
import com.fitconnect.booking.CheckoutService;
import com.fitconnect.events.KafkaEventPublisher;
import com.fitconnect.payment.SimulatedGateway;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The whole way of an event: database, Kafka, inbox. */
@SpringBootTest(properties = "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}")
@ActiveProfiles("kafka")
@DirtiesContext
@EmbeddedKafka(topics = {KafkaEventPublisher.TOPIC, KafkaEventPublisher.TOPIC + ".DLT"}, partitions = 3)
class KafkaDeliveryTest {

    @Autowired CheckoutService checkout;
    @Autowired SimulatedGateway gateway;
    @Autowired BookingService bookings;
    @Autowired JdbcClient db;
    @Autowired EmbeddedKafkaBroker broker;

    @Test
    void bookingEventReachesKafkaAndTheInbox() throws InterruptedException {
        long sessionId = db.sql("""
                insert into class_session (title, trainer, starts_at, capacity, demo)
                values ('k', 'k', now() + interval '1 day', 1, true) returning id""").query(Long.class).single();
        String email = UUID.randomUUID() + "@example.com";
        db.sql("""
                insert into membership (id, member_email, amount_paise, status, valid_until)
                values (?, ?, 0, 'ACTIVE', now() + interval '1 day')""").params(UUID.randomUUID(), email).update();
        Booking booking = checkout.start(UUID.randomUUID().toString(), sessionId, email);
        var approval = gateway.approve(booking.orderId());
        checkout.confirm(booking.id(), email, approval.paymentId(), approval.signature());

        var props = KafkaTestUtils.consumerProps("test", "false", broker);
        try (Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<>(
                props, new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            broker.consumeFromAnEmbeddedTopic(consumer, KafkaEventPublisher.TOPIC);
            boolean found = false;
            long deadline = System.currentTimeMillis() + 20_000;
            while (!found && System.currentTimeMillis() < deadline) {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    found |= booking.id().toString().equals(record.key());
                }
            }
            assertTrue(found, "event not received");
        }
        long until = System.currentTimeMillis() + 20_000;
        int delivered = 0;
        while (delivered == 0 && System.currentTimeMillis() < until) {
            Thread.sleep(200);
            delivered = db.sql("select count(*) from notification where email = ? and source like 'Kafka%'")
                    .param(email).query(Integer.class).single();
        }
        assertTrue(delivered == 1, "message not delivered");
    }
}
