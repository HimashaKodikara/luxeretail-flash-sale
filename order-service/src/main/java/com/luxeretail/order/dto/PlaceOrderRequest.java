package com.luxeretail.order.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Checkout request. Max 5 units per order keeps the flash sale fair. */
public record PlaceOrderRequest(
        @NotBlank @Size(max = 40) String sku,
        @Min(1) @Max(5) int quantity,
        @NotBlank @Email @Size(max = 254) String customerEmail) {
}
