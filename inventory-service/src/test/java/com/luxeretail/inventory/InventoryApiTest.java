package com.luxeretail.inventory;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.luxeretail.inventory.model.Product;
import com.luxeretail.inventory.repository.ProductRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class InventoryApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ProductRepository products;

    @Test
    void listsSeededProductsWithCacheHeader() throws Exception {
        mvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=10, public"))
                .andExpect(jsonPath("$[?(@.sku == 'LUX-WATCH-001')]").exists());
    }

    @Test
    void reserveDecrementsStockAndReturnsPrice() throws Exception {
        products.save(new Product("TEST-RES-1", "Test item", new BigDecimal("10.00"), 5));

        mvc.perform(post("/api/inventory/reserve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"TEST-RES-1\",\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unitPrice").value(10.00))
                .andExpect(jsonPath("$.remaining").value(3));
    }

    @Test
    void reserveMoreThanAvailableReturnsConflict() throws Exception {
        products.save(new Product("TEST-RES-2", "Scarce item", new BigDecimal("99.00"), 1));

        mvc.perform(post("/api/inventory/reserve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"TEST-RES-2\",\"quantity\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Sold out"));
    }

    @Test
    void unknownSkuReturnsNotFound() throws Exception {
        mvc.perform(post("/api/inventory/reserve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"NOPE\",\"quantity\":1}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidQuantityReturnsFieldValidationProblem() throws Exception {
        mvc.perform(post("/api/inventory/reserve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"LUX-WATCH-001\",\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.errors[0].field").value("quantity"))
                .andExpect(jsonPath("$.errors[0].message").value("must be greater than or equal to 1"))
                .andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist());
    }

    @Test
    void releaseReturnsStock() throws Exception {
        products.save(new Product("TEST-REL-1", "Returned item", new BigDecimal("5.00"), 0));

        mvc.perform(post("/api/inventory/release")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"TEST-REL-1\",\"quantity\":3}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/products/TEST-REL-1"))
                .andExpect(jsonPath("$.availableQty").value(3));
    }

    @Test
    void malformedJsonReturnsProblemDetail() throws Exception {
        mvc.perform(post("/api/inventory/reserve").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void unknownProductReturnsProblemDetail() throws Exception {
        mvc.perform(get("/api/products/NO-SUCH-PRODUCT"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
