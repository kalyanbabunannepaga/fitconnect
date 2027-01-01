package com.fitconnect.live;

import com.fitconnect.auth.CurrentUser;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** Online now, minutes ago, or not seen. */
class PresenceTest {

    private Instant now = Instant.parse("2027-01-01T10:00:00Z");
    private final Presence presence = new Presence(new Clock() {
        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    });
    private final CurrentUser admin = new CurrentUser(1, "admin@example.com", "Admin", true);
    private final CurrentUser member = new CurrentUser(2, "a@example.com", "Test", false);

    @Test
    void theDeskIsOnlineThenAFewMinutesGone() {
        assertThat(presence.desk()).isEqualTo(new Presence.Status(false, null));

        presence.arrived(admin);
        assertThat(presence.desk().online()).isTrue();

        presence.left(admin);
        now = now.plus(Duration.ofMinutes(7));
        assertThat(presence.desk()).isEqualTo(new Presence.Status(false, 7L));
    }

    @Test
    void membersAreListedWithoutTheAdmins() {
        presence.arrived(admin);
        presence.arrived(member);

        assertThat(presence.members()).containsOnlyKeys("a@example.com");
    }
}
