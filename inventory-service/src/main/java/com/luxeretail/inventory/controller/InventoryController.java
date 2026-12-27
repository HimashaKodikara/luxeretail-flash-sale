package com.luxeretail.inventory.controller;

import com.luxeretail.inventory.dto.ProductResponse;
import com.luxeretail.inventory.dto.Reservation;
import com.luxeretail.inventory.dto.StockRequest;
import com.luxeretail.inventory.service.InventoryService;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class InventoryController {

    /** Short public cache lets a CDN / Front Door absorb catalogue reads during the sale. */
    private static final CacheControl CATALOGUE_CACHE = CacheControl.maxAge(Duration.ofSeconds(10)).cachePublic();

    private final InventoryService inventory;

    public InventoryController(InventoryService inventory) {
        this.inventory = inventory;
    }

    @GetMapping("/products")
    public ResponseEntity<List<ProductResponse>> listProducts() {
        List<ProductResponse> products = inventory.listProducts().stream().map(ProductResponse::from).toList();
        return ResponseEntity.ok().cacheControl(CATALOGUE_CACHE).body(products);
    }

    @GetMapping("/products/{sku}")
    public ResponseEntity<ProductResponse> getProduct(@PathVariable String sku) {
        return ResponseEntity.ok().cacheControl(CATALOGUE_CACHE).body(ProductResponse.from(inventory.getProduct(sku)));
    }

    @PostMapping("/inventory/reserve")
    public Reservation reserve(@Valid @RequestBody StockRequest request) {
        return inventory.reserve(request.sku(), request.quantity());
    }

    @PostMapping("/inventory/release")
    public ResponseEntity<Void> release(@Valid @RequestBody StockRequest request) {
        inventory.release(request.sku(), request.quantity());
        return ResponseEntity.noContent().build();
    }
}
