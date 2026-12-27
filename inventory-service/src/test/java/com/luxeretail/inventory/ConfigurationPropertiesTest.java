package com.luxeretail.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.luxeretail.inventory.config.CorsProperties;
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
            .withPropertyValues("app.cors.allowed-origins=http://localhost:8080, http://localhost:5173");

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

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(CorsProperties.class)
    static class PropertiesConfiguration {
    }
}
