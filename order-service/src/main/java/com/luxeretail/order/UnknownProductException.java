package com.luxeretail.order;

public class UnknownProductException extends RuntimeException {

    public UnknownProductException(String sku) {
        super("Unknown product: " + sku);
    }
}
