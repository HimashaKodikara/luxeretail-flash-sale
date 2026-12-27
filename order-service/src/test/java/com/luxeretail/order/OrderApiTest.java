package com.luxeretail.order;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.luxeretail.order.client.InventoryClient;
import com.luxeretail.order.dto.Reservation;
import com.luxeretail.order.exception.InventoryUnavailableException;
import com.luxeretail.order.exception.OutOfStockException;
import com.luxeretail.order.exception.UnknownProductException;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@ActiveProfiles("test")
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

        MockHttpServletResponse response = mvc.perform(
                        post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(ORDER_JSON))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.total").value(498.00))
                .andReturn().getResponse();

        mvc.perform(get(response.getHeader("Location")))
                .andExpect(status().isOk())
                .andExpect(content().json(response.getContentAsString()));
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
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.errors[0].field").value("customerEmail"))
                .andExpect(jsonPath("$.errors[0].message").value("must be a well-formed email address"))
                .andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist());
    }

    @Test
    void unknownOrderReturnsNotFound() throws Exception {
        mvc.perform(get("/api/orders/" + UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void malformedJsonReturnsProblemDetail() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void unknownProductReturnsProblemDetail() throws Exception {
        when(inventory.reserve(anyString(), anyInt())).thenThrow(new UnknownProductException("NOPE"));
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(ORDER_JSON))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void invalidOrderIdReturnsProblemDetail() throws Exception {
        mvc.perform(get("/api/orders/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
