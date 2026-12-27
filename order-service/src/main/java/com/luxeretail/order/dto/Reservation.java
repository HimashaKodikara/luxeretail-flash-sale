package com.luxeretail.order.dto;

import java.math.BigDecimal;

/** Response from inventory-service POST /api/inventory/reserve. */
public record Reservation(String sku, int quantity, BigDecimal unitPrice, int remaining) {
}
