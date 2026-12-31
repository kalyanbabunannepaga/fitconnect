package com.fitconnect.web;

import com.fitconnect.assistant.AssistantService;
import com.fitconnect.booking.BookingService;
import com.fitconnect.booking.ClassSession;
import com.fitconnect.payment.PaymentGateway;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** What a visitor may see without logging in. */
@RestController
@RequestMapping("/api")
public class CatalogController {

    private final BookingService bookings;
    private final PaymentGateway gateway;
    private final AssistantService assistant;

    public CatalogController(BookingService bookings, PaymentGateway gateway, AssistantService assistant) {
        this.bookings = bookings;
        this.gateway = gateway;
        this.assistant = assistant;
    }

    /** How this server takes payments and answers chats. Only public values belong here. */
    @GetMapping("/config")
    public Map<String, String> config() {
        return Map.of("gateway", gateway.name(), "paymentKey", gateway.publicKey(), "assistant", assistant.mode());
    }

    /** The timetable with live seat counts. */
    @GetMapping("/sessions")
    public List<ClassSession> sessions() {
        return bookings.sessions();
    }
}
