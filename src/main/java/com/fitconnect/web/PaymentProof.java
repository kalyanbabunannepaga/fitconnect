package com.fitconnect.web;

import jakarta.validation.constraints.NotBlank;

/** What the payment window hands to the browser. It proves nothing until the server has checked the signature. */
public record PaymentProof(@NotBlank String paymentId, @NotBlank String signature) {
}
