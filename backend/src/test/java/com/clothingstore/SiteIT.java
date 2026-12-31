package com.clothingstore;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** The test resources contain a stand-in for the built Angular site. */
@IntegrationTest
class SiteIT {

    @Autowired
    private MockMvcTester mvc;

    @ParameterizedTest
    @ValueSource(strings = {"/index.html", "/login", "/products/linen-shirt-1a2b3c4d", "/admin/products/new"})
    void everyPageGetsTheCurrentStartPage(String path) {
        assertThat(mvc.get().uri(path))
                .hasStatusOk()
                .hasHeader("Cache-Control", "no-cache")
                .bodyText()
                .contains("<app-root>");
    }

    @Test
    void theHomePageOpens() {
        assertThat(mvc.get().uri("/")).hasStatusOk().hasForwardedUrl("index.html");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/main-TEST1234.js", "/media/font-TEST1234.woff2"})
    void fingerprintedFilesAreCachedForAYear(String path) {
        assertThat(mvc.get().uri(path)).hasStatusOk().hasHeader("Cache-Control", "max-age=31536000, public, immutable");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/main-OLD.js", "/missing.png", "/.env", "/application.yaml", "/../application.yaml"})
    void missingAndPrivateFilesAreNotFound(String path) {
        assertThat(mvc.get().uri(path))
                .satisfies(
                        result -> assertThat(result.getResponse().getStatus()).isIn(400, 404));
    }

    @Test
    void injectedScriptsAndFramingAreBlocked() {
        var policy = mvc.get().uri("/index.html").exchange().getResponse().getHeader("Content-Security-Policy");
        assertThat(policy)
                .contains("default-src 'self'", "frame-ancestors 'none'", "object-src 'none'")
                .doesNotContain("script-src", "unsafe-eval");
    }

    @Test
    void theSiteIsReadOnly() {
        assertThat(mvc.post().uri("/index.html").with(CsrfToken.csrf())).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
