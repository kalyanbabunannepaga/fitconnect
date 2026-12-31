package com.fitconnect.profile;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Creating and changing accounts. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123")
class AccountTest {

    @Autowired AccountService accounts;

    private final String email = UUID.randomUUID() + "@example.com";

    @Test
    void anAddressCanHaveOnlyOneAccountWhateverItsCase() {
        accounts.register("Test", email, "a-long-password");
        assertThatThrownBy(() -> accounts.register("Other", email.toUpperCase(), "a-long-password"))
                .hasMessage("An account with this email already exists");
    }

    /** BCrypt ignores everything after 72 bytes, and one letter can take up to four. */
    @Test
    void aPasswordThatWouldBeCutShortIsRefused() {
        String seventyTwoLettersButMoreBytes = "é".repeat(72);
        assertThatThrownBy(() -> accounts.register("Test", email, seventyTwoLettersButMoreBytes))
                .hasMessage("Choose a shorter password");
    }

    @Test
    void renamingTrimsTheName() {
        long id = accounts.register("Test", email, "a-long-password").id();
        assertThat(accounts.rename(id, "  New Name ").name()).isEqualTo("New Name");
    }

    @Test
    void anUnknownMemberCannotBeBlocked() {
        assertThatThrownBy(() -> accounts.setBlocked(-1, true)).hasMessage("Member not found");
    }
}
