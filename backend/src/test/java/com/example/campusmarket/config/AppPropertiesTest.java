package com.example.campusmarket.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AppPropertiesTest {
    @EnableConfigurationProperties(AppProperties.class)
    static class Config {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class)
            .withPropertyValues("campusmarket.allowed-email-domain=campus.example", "campusmarket.bcrypt-strength=10",
                    "campusmarket.jwt.issuer=i", "campusmarket.jwt.audience=a", "campusmarket.jwt.ttl=1h",
                    "campusmarket.login-limit.max-failures=5", "campusmarket.login-limit.window=1m",
                    "campusmarket.realtime.allowed-origins=http://localhost:3000",
                    "campusmarket.realtime.ticket-ttl=30s");

    @Test
    void refusesToStartWithoutASigningSecret() {
        runner.run(c -> assertThat(c).hasFailed());
    }

    @Test
    void refusesToStartWithAShortSigningSecret() {
        runner.withPropertyValues("campusmarket.jwt.secret=" + "x".repeat(31)).run(c -> assertThat(c).hasFailed());
    }

    @Test
    void startsWithALongSecretAndNeverPrintsIt() {
        String secret = "s3cr3t".repeat(8);
        runner.withPropertyValues("campusmarket.jwt.secret=" + secret).run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c.getBean(AppProperties.class).toString()).doesNotContain(secret);
        });
    }
}
