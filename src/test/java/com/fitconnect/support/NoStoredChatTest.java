package com.fitconnect.support;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/** Chat messages are private to the devices that hold them, so the database has nowhere to keep one. */
@SpringBootTest(properties = "app.outbox.poll-ms=3600000")
class NoStoredChatTest {

    @Autowired JdbcClient db;

    @Test
    void theDatabaseHasNoTableForChatMessages() {
        int tables = db.sql("select count(*) from information_schema.tables where table_name = 'support_message'")
                .query(Integer.class).single();

        assertThat(tables).isZero();
    }
}
