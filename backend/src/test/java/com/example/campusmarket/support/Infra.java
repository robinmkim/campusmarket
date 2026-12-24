package com.example.campusmarket.support;

import com.example.campusmarket.CampusMarketApplication;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;

/** Real PostgreSQL and Redis, started once per test run and removed by Testcontainers afterwards. */
public final class Infra {
    private Infra() {}

    public static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine")
            .withDatabaseName("campusmarket").withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=200");
    @SuppressWarnings("resource")
    public static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    /** Random per run: no signing key exists in the repository, not even a test one. */
    public static final String JWT_SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    public static final String ORIGIN = "http://web.test";

    static {
        POSTGRES.start();
        REDIS.start();
    }

    public static Map<String, String> properties() {
        return Map.ofEntries(
                Map.entry("DB_URL", POSTGRES.getJdbcUrl()),
                Map.entry("DB_USER", POSTGRES.getUsername()),
                Map.entry("DB_PASSWORD", POSTGRES.getPassword()),
                Map.entry("REDIS_HOST", REDIS.getHost()),
                Map.entry("REDIS_PORT", String.valueOf(REDIS.getMappedPort(6379))),
                Map.entry("JWT_SECRET", JWT_SECRET),
                Map.entry("WS_ALLOWED_ORIGINS", ORIGIN),
                Map.entry("BCRYPT_STRENGTH", "4"),
                Map.entry("LOGIN_MAX_FAILURES", "5"));
    }

    /** Boots another full copy of the application on its own port, sharing the same PostgreSQL and Redis. */
    public static ConfigurableApplicationContext startAnotherInstance(String... extraArgs) {
        // Spring joins a repeated argument with a comma instead of letting the last one win, so replace by name here.
        Map<String, String> args = new LinkedHashMap<>(properties());
        args.put("server.port", "0");
        args.put("spring.jmx.enabled", "false");
        for (String arg : extraArgs) {
            String[] nameAndValue = arg.substring("--".length()).split("=", 2);
            args.put(nameAndValue[0], nameAndValue[1]);
        }
        return new SpringApplicationBuilder(CampusMarketApplication.class)
                .run(args.entrySet().stream().map(e -> "--" + e.getKey() + "=" + e.getValue()).toArray(String[]::new));
    }
}
