package com.luxeretail.inventory.dto;

import java.math.BigDecimal;

/** Result of a successful reservation; unitPrice lets the order service price the order. */
public record Reservation(String sku, int quantity, BigDecimal unitPrice, int remaining) {
}
