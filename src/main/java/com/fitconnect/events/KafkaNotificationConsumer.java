package com.fitconnect.events;

import com.fitconnect.notify.NotificationService;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/** Reads booking events from Kafka. A message that keeps failing goes to a dead-letter topic. */
@Configuration
@Profile("kafka")
public class KafkaNotificationConsumer {

    static final String DEAD_LETTERS = KafkaEventPublisher.TOPIC + ".DLT";

    private final NotificationService notifications;

    public KafkaNotificationConsumer(NotificationService notifications) {
        this.notifications = notifications;
    }

    /** Stores one event in the inbox. An exception makes Kafka deliver it again, and then set it aside. */
    @KafkaListener(topics = KafkaEventPublisher.TOPIC, groupId = "notifications")
    public void onEvent(ConsumerRecord<String, String> record) {
        notifications.deliver(record.value(), "Kafka %s, partition %d, offset %d"
                .formatted(record.topic(), record.partition(), record.offset()));
    }

    @Bean
    NewTopic bookingEvents() {
        return TopicBuilder.name(KafkaEventPublisher.TOPIC).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic bookingDeadLetters() {
        return TopicBuilder.name(DEAD_LETTERS).partitions(3).replicas(1).build();
    }

    @Bean
    CommonErrorHandler kafkaErrors(KafkaTemplate<String, String> kafka) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, error) -> new TopicPartition(DEAD_LETTERS, record.partition()));
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000, 3));
    }
}
