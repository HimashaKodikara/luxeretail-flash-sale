package com.luxeretail.inventory.dto;

import com.luxeretail.inventory.model.Product;
import java.math.BigDecimal;

/** Public catalogue representation, independent of the persistence model. */
public record ProductResponse(String sku, String name, BigDecimal price, int availableQty) {

    public static ProductResponse from(Product product) {
        return new ProductResponse(product.getSku(), product.getName(), product.getPrice(), product.getAvailableQty());
    }
}
