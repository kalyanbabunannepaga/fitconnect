package com.fitconnect.assistant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PricesTest {

    @Test
    void everyAssistantIsToldTheRupeePrices() {
        assertThat(new ModelTools[] {new MemberModelTools(null), new AdminModelTools(null, null),
                new DeskModelTools(null, null)})
                .allSatisfy(tools -> assertThat(tools.instructions())
                        .contains("₹999", "₹299", "never dollars"));
    }
}
