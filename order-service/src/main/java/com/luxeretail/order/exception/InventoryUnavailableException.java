package com.luxeretail.order.exception;

public class InventoryUnavailableException extends RuntimeException {

    public InventoryUnavailableException(Throwable cause) {
        super("Inventory service is unavailable, please retry", cause);
    }
}
