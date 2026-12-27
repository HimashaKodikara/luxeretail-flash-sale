package com.luxeretail.order.exception;

public class OutOfStockException extends RuntimeException {

    public OutOfStockException(String sku) {
        super("Sold out: " + sku);
    }
}
