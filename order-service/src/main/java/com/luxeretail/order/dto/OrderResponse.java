package com.luxeretail.order.dto;

import com.luxeretail.order.model.CustomerOrder;
import com.luxeretail.order.model.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Public order representation, independent of the persistence model. */
public record OrderResponse(UUID id, String sku, int quantity, BigDecimal unitPrice,
                            BigDecimal total, String customerEmail, OrderStatus status, Instant createdAt) {

    public static OrderResponse from(CustomerOrder order) {
        return new OrderResponse(order.getId(), order.getSku(), order.getQuantity(), order.getUnitPrice(),
                order.getTotal(), order.getCustomerEmail(), order.getStatus(), order.getCreatedAt());
    }
}
