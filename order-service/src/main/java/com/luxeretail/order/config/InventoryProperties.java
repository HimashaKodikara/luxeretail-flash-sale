package com.luxeretail.order.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.inventory")
public record InventoryProperties(
        @NotBlank @Pattern(regexp = "https?://[^\\s]+") String baseUrl,
        @NotNull @DurationMin(millis = 1) Duration timeout) {
}
