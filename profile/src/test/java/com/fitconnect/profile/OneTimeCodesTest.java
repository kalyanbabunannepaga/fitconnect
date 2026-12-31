package com.fitconnect.profile;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

/** Making and comparing 6-digit codes. */
class OneTimeCodesTest {

    private final OneTimeCodes codes = new OneTimeCodes(new BCryptPasswordEncoder(4));

    @Test
    void aCodeHasSixDigitsAndIsStoredHashed() {
        String code = codes.create();
        String hash = codes.hash(code);
        assertThat(code).matches("\\d{6}");
        assertThat(hash).doesNotContain(code);
        assertThat(codes.matches(code, hash)).isTrue();
    }

    @Test
    void nothingMatchesAMissingCodeOrHash() {
        assertThat(codes.matches(null, codes.hash("123456"))).isFalse();
        assertThat(codes.matches("123456", null)).isFalse();
        assertThat(codes.matches(null, null)).isFalse();
    }
}
