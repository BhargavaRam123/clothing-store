package com.clothingstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@IntegrationTest
class ApplicationIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void runsAgainstPostgres18() {
        assertThat(jdbc.queryForObject("show server_version", String.class)).startsWith("18.");
    }

    @Test
    void readinessIsUpWhenTheDatabaseIsReachable() {
        assertThat(mvc.get().uri("/api/health/readiness"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("UP");
    }

    @Test
    void healthDoesNotRevealInternalDetails() {
        assertThat(mvc.get().uri("/api/health")).hasStatusOk().bodyJson().doesNotHavePath("$.components");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/does-not-exist", "/api/env", "/api/heapdump", "/login", "/"})
    void everythingNotListedAsPublicNeedsALogin(String path) {
        assertThat(mvc.get().uri(path))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/does-not-exist", "/api/env", "/api/heapdump"})
    void unknownPathsAndSensitiveEndpointsDoNotExistEvenForAdmins(String path) {
        assertThat(mvc.get().uri(path).with(user("admin").roles("ADMIN")))
                .hasStatus(HttpStatus.NOT_FOUND)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void apiDocsAreOffByDefault() {
        assertThat(mvc.get().uri("/v3/api-docs")).hasStatus(HttpStatus.NOT_FOUND);
    }
}
