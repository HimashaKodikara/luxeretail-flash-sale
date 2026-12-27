package com.luxeretail.inventory.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @Column(length = 40)
    private String sku;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "available_qty", nullable = false)
    private int availableQty;

    protected Product() {
        // for JPA
    }

    public Product(String sku, String name, BigDecimal price, int availableQty) {
        this.sku = sku;
        this.name = name;
        this.price = price;
        this.availableQty = availableQty;
    }

    public String getSku() {
        return sku;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getAvailableQty() {
        return availableQty;
    }
}
