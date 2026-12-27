package com.luxeretail.order;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.luxeretail.order.client.InventoryClient;
import com.luxeretail.order.dto.PlaceOrderRequest;
import com.luxeretail.order.dto.Reservation;
import com.luxeretail.order.exception.OutOfStockException;
import com.luxeretail.order.repository.OrderRepository;
import com.luxeretail.order.service.OrderService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Saga behaviour: stock is given back when the order cannot be stored. */
class OrderServiceTest {

    private final InventoryClient inventory = mock(InventoryClient.class);
    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderService service = new OrderService(inventory, orders);

    private final PlaceOrderRequest request = new PlaceOrderRequest("LUX-BAG-002", 1, "a@example.com");

    @Test
    void releasesStockWhenOrderCannotBeSaved() {
        when(inventory.reserve("LUX-BAG-002", 1))
                .thenReturn(new Reservation("LUX-BAG-002", 1, new BigDecimal("179.00"), 149));
        when(orders.save(any())).thenThrow(new IllegalStateException("database down"));

        assertThatThrownBy(() -> service.placeOrder(request)).isInstanceOf(IllegalStateException.class);
        verify(inventory).release("LUX-BAG-002", 1);
    }

    @Test
    void doesNotReleaseWhenReservationFails() {
        when(inventory.reserve("LUX-BAG-002", 1)).thenThrow(new OutOfStockException("LUX-BAG-002"));

        assertThatThrownBy(() -> service.placeOrder(request)).isInstanceOf(OutOfStockException.class);
        verify(inventory, never()).release(any(), anyInt());
        verify(orders, never()).save(any());
    }

    @Test
    void compensationFailureDoesNotHideOriginalError() {
        when(inventory.reserve("LUX-BAG-002", 1))
                .thenReturn(new Reservation("LUX-BAG-002", 1, new BigDecimal("179.00"), 149));
        when(orders.save(any())).thenThrow(new IllegalStateException("database down"));
        doThrow(new RuntimeException("inventory down"))
                .when(inventory).release("LUX-BAG-002", 1);

        assertThatThrownBy(() -> service.placeOrder(request))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("database down");
    }
}
