package com.luxeretail.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.luxeretail.order.config.CorsProperties;
import com.luxeretail.order.config.InventoryProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.TestConfiguration;

class ConfigurationPropertiesTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(PropertiesConfiguration.class)
            .withPropertyValues("app.cors.allowed-origins=http://localhost:8080, http://localhost:5173")
            .withPropertyValues("app.inventory.base-url=http://localhost:8081", "app.inventory.timeout=3s");

    @Test
    void bindsAndTrimsCommaSeparatedOrigins() {
        context.run(application -> {
            assertThat(application).hasNotFailed();
            assertThat(application.getBean(CorsProperties.class).allowedOrigins())
                    .containsExactly("http://localhost:8080", "http://localhost:5173");
        });
    }

    @Test
    void rejectsEmptyOriginsAtStartup() {
        context.withPropertyValues("app.cors.allowed-origins=")
                .run(application -> assertThat(application).hasFailed());
    }

    @Test
    void rejectsNonPositiveTimeoutAtStartup() {
        context.withPropertyValues("app.inventory.timeout=0ms")
                .run(application -> assertThat(application).hasFailed());
    }

    @Test
    void rejectsNonHttpInventoryUrlAtStartup() {
        context.withPropertyValues("app.inventory.base-url=ftp://localhost:8081")
                .run(application -> assertThat(application).hasFailed());
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties({CorsProperties.class, InventoryProperties.class})
    static class PropertiesConfiguration {
    }
}
