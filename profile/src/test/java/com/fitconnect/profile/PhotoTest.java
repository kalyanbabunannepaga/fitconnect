package com.fitconnect.profile;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A picture is shown to other people, so only real, small JPEGs may be stored. */
@SpringBootTest(properties = "app.jwt-secret=test-only-secret-that-is-long-enough-123")
class PhotoTest {

    @Autowired AccountService accounts;
    @Autowired PhotoService photos;

    @Test
    void onlyARealJpegIsSaved() {
        long id = accounts.register("Test", UUID.randomUUID() + "@example.com", UUID.randomUUID().toString()).id();
        String jpeg = "data:image/jpeg;base64,"
                + Base64.getEncoder().encodeToString(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0});
        assertThat(photos.find(id)).isNull();

        photos.save(id, jpeg);
        assertThat(photos.find(id)).isEqualTo(jpeg);
        assertThatThrownBy(() -> photos.save(id, "data:image/svg+xml;base64,PHN2Zz4="))
                .isInstanceOf(ApiException.class);

        photos.save(id, null);
        assertThat(photos.find(id)).isNull();
    }

    @Test
    void aDeletedAccountIsNotFoundInsteadOfAServerError() {
        assertThatThrownBy(() -> photos.find(-1)).isInstanceOf(ApiException.class).hasMessage("Account not found");
    }
}
