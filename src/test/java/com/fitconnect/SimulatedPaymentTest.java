package com.fitconnect;

import com.fitconnect.booking.BookingService;
import com.fitconnect.membership.MembershipService;
import com.fitconnect.payment.SimulatedGateway;
import com.fitconnect.web.SimulatedPaymentController;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Approving a payment without paying must be impossible once a real provider is set up. */
class SimulatedPaymentTest {

    private final ApplicationContextRunner app = new ApplicationContextRunner()
            .withBean(BookingService.class, () -> mock(BookingService.class))
            .withBean(MembershipService.class, () -> mock(MembershipService.class))
            .withUserConfiguration(SimulatedGateway.class, SimulatedPaymentController.class);

    @Test
    void existsOnlyWithoutARazorpayKey() {
        app.run(context -> assertThat(context).hasSingleBean(SimulatedPaymentController.class));
        app.withPropertyValues("app.razorpay.key-id=rzp_test_example").run(context -> assertThat(context)
                .doesNotHaveBean(SimulatedPaymentController.class).doesNotHaveBean(SimulatedGateway.class));
    }
}
