package com.clothingstore;

import static com.clothingstore.CsrfToken.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Finds the admin endpoints itself, so new ones are covered without anybody remembering to add them. */
@IntegrationTest
class AdminEndpointsIT {

    record Endpoint(HttpMethod method, String path, String controller) {}

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;

    @TestFactory
    List<DynamicTest> customersAndVisitorsAreRefused() {
        var admin = endpoints().stream()
                .filter(endpoint -> endpoint.path().startsWith("/api/v1/admin/"))
                .toList();
        assertThat(admin).hasSizeGreaterThanOrEqualTo(9);
        return admin.stream()
                .map(endpoint -> DynamicTest.dynamicTest(endpoint.method() + " " + endpoint.path(), () -> {
                    var path = endpoint.path()
                            .replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
                    assertThat(mvc.method(endpoint.method())
                                    .uri(path)
                                    .with(csrf())
                                    .with(user("customer").roles("CUSTOMER")))
                            .hasStatus(HttpStatus.FORBIDDEN);
                    assertThat(mvc.method(endpoint.method()).uri(path).with(csrf()))
                            .hasStatus(HttpStatus.UNAUTHORIZED);
                }))
                .toList();
    }

    @Test
    void adminControllersOnlyUseAdminPaths() {
        assertThat(endpoints())
                .filteredOn(endpoint -> endpoint.controller().startsWith("Admin"))
                .isNotEmpty()
                .allMatch(endpoint -> endpoint.path().startsWith("/api/v1/admin/"));
    }

    private List<Endpoint> endpoints() {
        return mappings.getHandlerMethods().entrySet().stream()
                .flatMap(entry -> entry.getKey().getPatternValues().stream()
                        .flatMap(path -> entry.getKey().getMethodsCondition().getMethods().stream()
                                .map(method -> new Endpoint(
                                        method.asHttpMethod(),
                                        path,
                                        entry.getValue().getBeanType().getSimpleName()))))
                .toList();
    }
}
