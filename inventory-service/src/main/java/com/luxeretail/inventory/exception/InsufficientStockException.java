package com.luxeretail.inventory.exception;

public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(String sku, int requested) {
        super("Not enough stock for " + sku + " (requested " + requested + ")");
    }
}
