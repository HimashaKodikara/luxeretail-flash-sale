package com.luxeretail.inventory;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    private final ProductRepository products;

    public InventoryService(ProductRepository products) {
        this.products = products;
    }

    @Transactional(readOnly = true)
    public List<Product> listProducts() {
        return products.findAll();
    }

    @Transactional(readOnly = true)
    public Product getProduct(String sku) {
        return products.findById(sku).orElseThrow(() -> new ProductNotFoundException(sku));
    }

    @Transactional
    public Reservation reserve(String sku, int quantity) {
        if (products.reserve(sku, quantity) == 0) {
            if (!products.existsById(sku)) {
                throw new ProductNotFoundException(sku);
            }
            throw new InsufficientStockException(sku, quantity);
        }
        Product product = getProduct(sku);
        return new Reservation(sku, quantity, product.getPrice(), product.getAvailableQty());
    }

    /** Compensating action used by the order service when an order cannot be saved. */
    @Transactional
    public void release(String sku, int quantity) {
        if (products.release(sku, quantity) == 0) {
            throw new ProductNotFoundException(sku);
        }
    }
        public int complexityDemo(int a, int b, int c, int d) {
        int result = 0;

        if (a > 0) {
            if (b > 0) {
                if (c > 0) {
                    if (d > 0) {
                        for (int i = 0; i < a; i++) {
                            if (i % 2 == 0) {
                                result++;
                            }
                        }
                    }
                }
            }
        }

        return result;
    }
}
