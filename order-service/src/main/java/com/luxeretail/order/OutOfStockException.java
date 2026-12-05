package com.luxeretail.order;

public class OutOfStockException extends RuntimeException {

    public OutOfStockException(String sku) {
        super("Sold out: " + sku);
    }
}
