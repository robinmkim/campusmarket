package com.example.campusmarket.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.campusmarket.auth.AuthDtos.LoginRequest;
import com.example.campusmarket.auth.AuthService;
import com.example.campusmarket.support.ApiTest;
import com.example.campusmarket.support.Infra;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

class DemoDataTest extends ApiTest {
    private static final String DEMO_PASSWORD = "only-for-this-test";

    private static String[] demoArgs(String password) {
        String url = Infra.POSTGRES.getJdbcUrl().replace("/campusmarket", "/demo_seed");
        return new String[] {"--spring.profiles.active=demo", "--DB_URL=" + url, "--DEMO_USER_PASSWORD=" + password};
    }

    @Test
    void seedsOnceWithThePasswordFromTheEnvironmentAndOnlyUnderTheDemoProfile() {
        // This test's own context runs without the profile.
        assertThat(jdbc.queryForObject("select count(*) from users where email like '%.demo@%'", Integer.class)).isZero();

        jdbc.execute("create database demo_seed");
        try (ConfigurableApplicationContext app = Infra.startAnotherInstance(demoArgs(DEMO_PASSWORD))) {
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("select current_database()", String.class))
                    .isEqualTo("demo_seed");
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("select count(*) from listings", Integer.class))
                    .isEqualTo(24);
            assertThat(app.getBean(AuthService.class).login(new LoginRequest("ava.demo@campus.example", DEMO_PASSWORD))
                    .user().displayName()).isEqualTo("Ava Demo");
        }
        try (ConfigurableApplicationContext again = Infra.startAnotherInstance(demoArgs(DEMO_PASSWORD))) {
            assertThat(again.getBean(JdbcTemplate.class).queryForObject("select count(*) from listings", Integer.class))
                    .isEqualTo(24);
        }
        assertThatThrownBy(() -> Infra.startAnotherInstance(demoArgs("short"))).rootCause()
                .hasMessageContaining("DEMO_USER_PASSWORD");
    }
}
