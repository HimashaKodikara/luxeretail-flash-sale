package com.luxeretail.order.exception;

public class UnknownProductException extends RuntimeException {

    public UnknownProductException(String sku) {
        super("Unknown product: " + sku);
    }
}
