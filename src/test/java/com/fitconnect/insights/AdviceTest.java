package com.fitconnect.insights;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdviceTest {

    @Test
    void waitingOrNearlyFullAsksForASlotAndNearlyEmptyIsQuiet() {
        assertThat(Advice.of(0.3, 1)).isEqualTo(Advice.ADD_SLOT);
        assertThat(Advice.of(0.8, 0)).isEqualTo(Advice.ADD_SLOT);
        assertThat(Advice.of(0.5, 0)).isEqualTo(Advice.FINE);
        assertThat(Advice.of(0.2, 0)).isEqualTo(Advice.QUIET);
    }
}
