package com.luxeretail.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.luxeretail.order.client.InventoryClient;
import com.luxeretail.order.config.InventoryProperties;
import com.luxeretail.order.dto.Reservation;
import com.luxeretail.order.exception.InventoryUnavailableException;
import com.luxeretail.order.exception.OutOfStockException;
import com.luxeretail.order.exception.UnknownProductException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;

/** Exercises the real HTTP client against a tiny stub of inventory-service. */
class InventoryClientTest {

    private HttpServer server;
    private InventoryClient client;
    private int nextStatus;
    private String nextBody;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] body = nextBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(nextStatus, body.length == 0 ? -1 : body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        String baseUrl = "http://localhost:" + server.getAddress().getPort();
        client = new InventoryClient(RestClient.builder(), new InventoryProperties(baseUrl, Duration.ofSeconds(2)));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void respond(int status, String body) {
        nextStatus = status;
        nextBody = body;
    }

    @Test
    void reserveReturnsReservation() {
        respond(200, "{\"sku\":\"LUX-WATCH-001\",\"quantity\":1,\"unitPrice\":249.00,\"remaining\":99}");

        Reservation reservation = client.reserve("LUX-WATCH-001", 1);

        assertThat(reservation.unitPrice()).isEqualByComparingTo("249.00");
        assertThat(reservation.remaining()).isEqualTo(99);
    }

    @Test
    void conflictMeansSoldOut() {
        respond(409, "{\"title\":\"Sold out\"}");
        assertThatThrownBy(() -> client.reserve("LUX-WATCH-001", 1)).isInstanceOf(OutOfStockException.class);
    }

    @Test
    void notFoundMeansUnknownProduct() {
        respond(404, "{}");
        assertThatThrownBy(() -> client.reserve("NOPE", 1)).isInstanceOf(UnknownProductException.class);
    }

    @Test
    void serverErrorMeansInventoryUnavailable() {
        respond(500, "{}");
        assertThatThrownBy(() -> client.reserve("LUX-WATCH-001", 1))
                .isInstanceOf(InventoryUnavailableException.class);
    }

    @Test
    void connectionFailureMeansInventoryUnavailable() {
        server.stop(0);
        assertThatThrownBy(() -> client.reserve("LUX-WATCH-001", 1))
                .isInstanceOf(InventoryUnavailableException.class);
    }

    @Test
    void releaseSucceedsOnNoContent() {
        respond(204, "");
        assertThatCode(() -> client.release("LUX-WATCH-001", 1)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not-json", "{}", "{\"sku\":\"LUX-WATCH-001\",\"quantity\":1}"})
    void invalidReservationMeansInventoryUnavailable(String body) {
        respond(200, body);
        assertThatThrownBy(() -> client.reserve("LUX-WATCH-001", 1))
                .isInstanceOf(InventoryUnavailableException.class);
    }

    @Test
    void unexpectedClientErrorMeansInventoryUnavailable() {
        respond(400, "{}");
        assertThatThrownBy(() -> client.reserve("LUX-WATCH-001", 1))
                .isInstanceOf(InventoryUnavailableException.class);
    }
}
