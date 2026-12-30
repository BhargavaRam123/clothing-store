package com.clothingstore;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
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

    @Test
    void unknownPathsReturnAProblemDocument() {
        assertThat(mvc.get().uri("/api/v1/does-not-exist"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void sensitiveActuatorEndpointsAndApiDocsAreNotExposed() {
        assertThat(mvc.get().uri("/api/env")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/heapdump")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/v3/api-docs")).hasStatus(HttpStatus.NOT_FOUND);
    }
}
