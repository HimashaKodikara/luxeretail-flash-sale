package com.luxeretail.inventory.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body for reserve and release calls. Max 10 per call limits flash-sale hoarding. */
public record StockRequest(
        @NotBlank @Size(max = 40) String sku,
        @Min(1) @Max(10) int quantity) {
}
