package com.luxeretail.order;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class OrderApiTest {

    private static final String ORDER_JSON =
            "{\"sku\":\"LUX-WATCH-001\",\"quantity\":2,\"customerEmail\":\"shopper@example.com\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private InventoryClient inventory;

    @Test
    void placesOrderAndCalculatesTotal() throws Exception {
        when(inventory.reserve("LUX-WATCH-001", 2))
                .thenReturn(new Reservation("LUX-WATCH-001", 2, new BigDecimal("249.00"), 98));

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(ORDER_JSON))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.total").value(498.00));
    }

    @Test
    void soldOutReturnsConflict() throws Exception {
        when(inventory.reserve(anyString(), anyInt())).thenThrow(new OutOfStockException("LUX-WATCH-001"));

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(ORDER_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Sold out"));
    }

    @Test
    void inventoryDownReturnsServiceUnavailable() throws Exception {
        when(inventory.reserve(anyString(), anyInt()))
                .thenThrow(new InventoryUnavailableException(new RuntimeException("timeout")));

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(ORDER_JSON))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void invalidEmailIsRejected() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"LUX-WATCH-001\",\"quantity\":1,\"customerEmail\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownOrderReturnsNotFound() throws Exception {
        mvc.perform(get("/api/orders/" + UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }
}
