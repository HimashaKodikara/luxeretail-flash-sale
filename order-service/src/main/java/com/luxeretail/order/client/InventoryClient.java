package com.luxeretail.order.client;

import com.luxeretail.order.config.InventoryProperties;
import com.luxeretail.order.dto.Reservation;
import com.luxeretail.order.exception.InventoryUnavailableException;
import com.luxeretail.order.exception.OutOfStockException;
import com.luxeretail.order.exception.UnknownProductException;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Calls inventory-service over HTTP. Configurable connect and read timeouts bound
 * dependency waits and translate failed or invalid responses into a 503.
 */
@Component
public class InventoryClient {

    private final RestClient rest;

    public InventoryClient(RestClient.Builder builder, InventoryProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.timeout());
        factory.setReadTimeout(properties.timeout());
        this.rest = builder.baseUrl(properties.baseUrl()).requestFactory(factory).build();
    }

    public Reservation reserve(String sku, int quantity) {
        try {
            Reservation reservation = rest.post()
                    .uri("/api/inventory/reserve")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("sku", sku, "quantity", quantity))
                    .retrieve()
                    .body(Reservation.class);
            if (reservation == null || reservation.unitPrice() == null) {
                throw new RestClientException("Inventory returned an incomplete reservation");
            }
            return reservation;
        } catch (HttpClientErrorException.Conflict soldOut) {
            throw new OutOfStockException(sku);
        } catch (HttpClientErrorException.NotFound missing) {
            throw new UnknownProductException(sku);
        } catch (RestClientException down) {
            throw new InventoryUnavailableException(down);
        }
    }

    public void release(String sku, int quantity) {
        rest.post()
                .uri("/api/inventory/release")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("sku", sku, "quantity", quantity))
                .retrieve()
                .toBodilessEntity();
    }
}
