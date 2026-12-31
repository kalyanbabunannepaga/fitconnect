package com.fitconnect.payment;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

/** Razorpay in test mode. It refuses live keys, so this app can never take real money. */
@Component
@ConditionalOnExpression("'${app.razorpay.key-id:}' != ''")
public class RazorpayGateway implements PaymentGateway {

    private final String keyId;
    private final String keySecret;
    private final RestClient http;

    public RazorpayGateway(@Value("${app.razorpay.key-id}") String keyId,
                           @Value("${app.razorpay.key-secret}") String keySecret) {
        if (!keyId.startsWith("rzp_test_")) {
            throw new IllegalStateException("This demo only accepts Razorpay TEST keys (rzp_test_...)");
        }
        this.keyId = keyId;
        this.keySecret = keySecret;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder()
                .requestFactory(factory)
                .baseUrl("https://api.razorpay.com/v1")
                .defaultHeaders(h -> h.setBasicAuth(keyId, keySecret))
                .build();
    }

    @Override
    public String name() {
        return "razorpay";
    }

    @Override
    public String publicKey() {
        return keyId;
    }

    @Override
    public String createOrder(int amountPaise, String receipt) {
        JsonNode body = http.post().uri("/orders")
                .body(Map.of("amount", amountPaise, "currency", "INR", "receipt", receipt))
                .retrieve().body(JsonNode.class);
        return body.get("id").asText();
    }

    @Override
    public boolean verify(String orderId, String paymentId, String signature) {
        return Hmac.matches(Hmac.sign(keySecret, orderId + "|" + paymentId), signature);
    }

    @Override
    public void refund(String paymentId, int amountPaise) {
        http.post().uri("/payments/{id}/refund", paymentId)
                .body(Map.of("amount", amountPaise))
                .retrieve().toBodilessEntity();
    }
}
