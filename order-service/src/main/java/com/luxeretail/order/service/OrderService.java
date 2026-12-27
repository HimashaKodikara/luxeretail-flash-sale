package com.luxeretail.order.service;

import com.luxeretail.order.client.InventoryClient;
import com.luxeretail.order.dto.PlaceOrderRequest;
import com.luxeretail.order.dto.Reservation;
import com.luxeretail.order.exception.OrderNotFoundException;
import com.luxeretail.order.model.CustomerOrder;
import com.luxeretail.order.repository.OrderRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Places orders with a simple saga: reserve stock in inventory-service first, then save
 * the order locally. If saving fails, a compensating "release" gives the stock back.
 */
@Service
public class OrderService {

    private static final Logger LOG = LoggerFactory.getLogger(OrderService.class);

    private final InventoryClient inventory;
    private final OrderRepository orders;

    public OrderService(InventoryClient inventory, OrderRepository orders) {
        this.inventory = inventory;
        this.orders = orders;
    }

    public CustomerOrder placeOrder(PlaceOrderRequest request) {
        Reservation reservation = inventory.reserve(request.sku(), request.quantity());
        try {
            CustomerOrder order = CustomerOrder.confirmed(
                    request.sku(), request.quantity(), reservation.unitPrice(), request.customerEmail());
            return orders.save(order);
        } catch (RuntimeException saveFailed) {
            compensate(request);
            throw saveFailed;
        }
    }

    public CustomerOrder getOrder(UUID id) {
        return orders.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
    }

    private void compensate(PlaceOrderRequest request) {
        try {
            inventory.release(request.sku(), request.quantity());
            LOG.warn("Order save failed; released {} x {}", request.quantity(), request.sku());
        } catch (RuntimeException releaseFailed) {
            // Would go to a dead-letter queue (e.g. Azure Service Bus) in production.
            LOG.error("Compensation failed for {} x {}", request.quantity(), request.sku(), releaseFailed);
        }
    }
}
