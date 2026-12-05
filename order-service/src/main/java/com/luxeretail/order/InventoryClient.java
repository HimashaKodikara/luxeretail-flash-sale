package com.luxeretail.order;

import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Calls inventory-service over HTTP. Tight timeouts keep checkout under the 2 s target:
 * a slow dependency fails fast with 503 instead of tying up request threads.
 */
@Component
public class InventoryClient {

    private final RestClient rest;

    public InventoryClient(RestClient.Builder builder,
                           @Value("${app.inventory.base-url}") String baseUrl,
                           @Value("${app.inventory.timeout}") Duration timeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        this.rest = builder.baseUrl(baseUrl).requestFactory(factory).build();
    }

    public Reservation reserve(String sku, int quantity) {
        try {
            return rest.post()
                    .uri("/api/inventory/reserve")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("sku", sku, "quantity", quantity))
                    .retrieve()
                    .body(Reservation.class);
        } catch (HttpClientErrorException.Conflict soldOut) {
            throw new OutOfStockException(sku);
        } catch (HttpClientErrorException.NotFound missing) {
            throw new UnknownProductException(sku);
        } catch (ResourceAccessException | HttpServerErrorException down) {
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
