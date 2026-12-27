package com.luxeretail.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.luxeretail.inventory.exception.InsufficientStockException;
import com.luxeretail.inventory.model.Product;
import com.luxeretail.inventory.repository.ProductRepository;
import com.luxeretail.inventory.service.InventoryService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Proves the atomic reservation never oversells when many shoppers check out at once. */
@SpringBootTest
@ActiveProfiles("test")
class FlashSaleConcurrencyTest {

    private static final String SKU = "TEST-FLASH";
    private static final int STOCK = 50;
    private static final int SHOPPERS = 120;

    @Autowired
    private InventoryService inventory;

    @Autowired
    private ProductRepository products;

    @Test
    void concurrentCheckoutsNeverOversell() throws Exception {
        products.save(new Product(SKU, "Flash item", new BigDecimal("1.00"), STOCK));

        List<Callable<Boolean>> attempts = new ArrayList<>();
        for (int i = 0; i < SHOPPERS; i++) {
            attempts.add(this::tryReserveOne);
        }

        int succeeded = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(16)) {
            for (Future<Boolean> result : pool.invokeAll(attempts)) {
                if (Boolean.TRUE.equals(result.get())) {
                    succeeded++;
                }
            }
        }

        assertThat(succeeded).isEqualTo(STOCK);
        assertThat(products.findById(SKU).orElseThrow().getAvailableQty()).isZero();
    }

    private boolean tryReserveOne() {
        try {
            inventory.reserve(SKU, 1);
            return true;
        } catch (InsufficientStockException soldOut) {
            return false;
        }
    }
}
