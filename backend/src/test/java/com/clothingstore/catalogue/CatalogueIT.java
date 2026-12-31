package com.clothingstore.catalogue;

import static com.clothingstore.CsrfToken.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.clothingstore.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@IntegrationTest
class CatalogueIT {

    private static final String ADMIN = "/api/v1/admin/products";
    private static final String SHOP = "/api/v1/products";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyCatalogue() {
        jdbc.update("delete from product_image");
        jdbc.update("delete from product_variant");
        jdbc.update("delete from product");
    }

    @Test
    void adminPublishesAProductAndVisitorsSeeIt() {
        var id = create("Linen Shirt", "Cool in summer", "SHIRTS", 149_900);
        addVariant(id, "m", "Sky Blue", 3);
        addVariant(id, "L", "Sky Blue", 0);
        addImage(id);
        assertThat(names("")).isEmpty();

        assertThat(setStatus(id, "ACTIVE")).hasStatusOk();
        assertThat(names("")).containsExactly("Linen Shirt");

        String slug = read(shop(""), "$.items[0].slug");
        var page = mvc.get().uri(SHOP + "/" + slug).exchange();
        assertThat(page).hasStatusOk();
        assertThat(this.<Integer>read(page, "$.pricePaise")).isEqualTo(149_900);
        assertThat(this.<List<String>>read(page, "$.variants[*].size")).containsExactly("M", "L");
        assertThat(this.<List<Boolean>>read(page, "$.variants[*].inStock")).containsExactly(true, false);
        assertThat(page).bodyText().doesNotContain("\"stock\"", "\"version\"");

        assertThat(setStatus(id, "ARCHIVED")).hasStatusOk();
        assertThat(names("")).isEmpty();
        assertThat(mvc.get().uri(SHOP + "/" + slug)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void publishingNeedsASizeAndAnImage() {
        var id = create("Shirt", "Plain", "SHIRTS", 50_000);
        assertThat(setStatus(id, "ACTIVE")).hasStatus(HttpStatus.CONFLICT);
        addVariant(id, "M", "White", 1);
        assertThat(setStatus(id, "ACTIVE")).hasStatus(HttpStatus.CONFLICT);
        addImage(id);
        assertThat(setStatus(id, "ACTIVE")).hasStatusOk();
    }

    @Test
    void visitorsCanSearchAndFilter() {
        publish("Linen Shirt", "Breathable summer wear", "SHIRTS", "M", "Blue", 5);
        publish("Denim Jacket", "Warm and tough", "JACKETS", "L", "Blue", 5);
        publish("Cotton Shirt", "Everyday basics", "SHIRTS", "L", "White", 0);

        assertThat(names("")).containsExactly("Cotton Shirt", "Denim Jacket", "Linen Shirt");
        assertThat(names("?q=shirts")).containsExactly("Cotton Shirt", "Linen Shirt");
        assertThat(names("?q=summer")).containsExactly("Linen Shirt");
        assertThat(names("?category=JACKETS")).containsExactly("Denim Jacket");
        assertThat(names("?colour=blue&size=l")).containsExactly("Denim Jacket");
        assertThat(names("?size=L&category=SHIRTS")).isEmpty(); // out of stock in that size
        assertThat(names("?q=nothing")).isEmpty();

        var filters = mvc.get().uri(SHOP + "/filters").exchange();
        assertThat(this.<List<String>>read(filters, "$.categories")).containsExactly("SHIRTS", "JACKETS");
        assertThat(this.<List<String>>read(filters, "$.sizes")).containsExactly("M", "L");
        assertThat(this.<List<String>>read(filters, "$.colours")).containsExactly("Blue");
    }

    @Test
    void listsAreSplitIntoPages() {
        for (int i = 1; i <= 5; i++) {
            publish("Shirt " + i, "Plain", "SHIRTS", "M", "Blue", 1);
        }
        assertThat(names("?pageSize=2")).containsExactly("Shirt 5", "Shirt 4");
        assertThat(names("?pageSize=2&page=2")).containsExactly("Shirt 1");
        assertThat(this.<Integer>read(shop("?pageSize=2&page=9"), "$.totalItems"))
                .isEqualTo(5);
    }

    @ParameterizedTest
    @ValueSource(strings = {"?q=' or 1=1 --", "?q=\"((", "?q=%26|!:*", "?colour=' or '1'='1"})
    void oddSearchesAreJustSearches(String query) {
        publish("Shirt", "Plain", "SHIRTS", "M", "Blue", 1);
        assertThat(shop(query)).hasStatusOk();
        assertThat(names(query)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"?page=-1", "?pageSize=1000", "?category=HATS", "?q=\u0000", "?page=x"})
    void invalidListRequestsAreRefused(String query) {
        assertThat(shop(query)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void invalidProductsAreRefused() {
        assertThat(sendJson(HttpMethod.POST, ADMIN, """
                        {"name": " ", "description": "x", "category": "SHIRTS", "pricePaise": 0}"""))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyText()
                .contains("\"name\"", "\"pricePaise\"");
    }

    @Test
    void anOldCopyCannotOverwriteANewerEdit() {
        var id = create("Shirt", "Plain", "SHIRTS", 50_000);
        assertThat(update(id, "First edit", 0)).hasStatusOk();
        assertThat(update(id, "Second edit", 0)).hasStatus(HttpStatus.CONFLICT);
        assertThat(this.<String>read(admin(id), "$.name")).isEqualTo("First edit");
    }

    @Test
    void onlyOneOfManySimultaneousEditsWins() throws Exception {
        var id = create("Shirt", "Plain", "SHIRTS", 50_000);
        Callable<Integer> edit = () -> update(id, "Edit", 0).getResponse().getStatus();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var statuses = pool.invokeAll(Collections.nCopies(8, edit)).stream()
                    .map(result -> result.resultNow())
                    .toList();
            assertThat(statuses).containsOnlyOnce(200).containsOnly(200, 409);
        }
    }

    @Test
    void theSameSizeAndColourCannotBeAddedTwice() {
        var id = create("Shirt", "Plain", "SHIRTS", 50_000);
        addVariant(id, "M", "Blue", 1);
        assertThat(postVariant(id, "m", "BLUE", 1)).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void simultaneousStockChangesAreAllCounted() throws Exception {
        var variant = addVariant(create("Shirt", "Plain", "SHIRTS", 50_000), "M", "Blue", 0);
        Callable<Integer> add = () -> changeStock(variant, 1).getResponse().getStatus();
        try (var pool = Executors.newFixedThreadPool(8)) {
            assertThat(pool.invokeAll(Collections.nCopies(40, add))).allMatch(result -> result.resultNow() == 200);
        }
        assertThat(jdbc.queryForObject("select stock from product_variant", Integer.class))
                .isEqualTo(40);
    }

    @Test
    void stockCannotGoBelowZero() {
        var variant = addVariant(create("Shirt", "Plain", "SHIRTS", 50_000), "M", "Blue", 2);
        assertThat(changeStock(variant, -3)).hasStatus(HttpStatus.CONFLICT);
        assertThat(this.<Integer>read(changeStock(variant, 3), "$.stock")).isEqualTo(5);
        assertThat(this.<Integer>read(changeStock(variant, -5), "$.stock")).isZero();
        assertThat(changeStock(UUID.randomUUID().toString(), 1)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void imagesAreStoredServedAndDeleted() {
        var id = create("Shirt", "Plain", "SHIRTS", 50_000);
        var image = addImage(id);
        String url = read(image, "$.url");
        assertThat(mvc.get().uri(url))
                .hasStatusOk()
                .hasContentType(MediaType.IMAGE_JPEG)
                .hasHeader("Cache-Control", "max-age=31536000, public, immutable")
                .hasHeader("X-Content-Type-Options", "nosniff");

        assertThat(deleteImage(id, read(image, "$.id"))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri(url)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void aProductInTheShopKeepsAtLeastOneImage() {
        var id = publish("Shirt", "Plain", "SHIRTS", "M", "Blue", 1);
        String only = read(admin(id), "$.images[0].id");
        assertThat(deleteImage(id, only)).hasStatus(HttpStatus.CONFLICT);
        addImage(id);
        assertThat(deleteImage(id, only)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(deleteImage(id, only)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void uploadsThatAreNotImagesAreRefusedAndTheNumberIsLimited() {
        var id = create("Shirt", "Plain", "SHIRTS", 50_000);
        assertThat(upload(id, "<svg onload=alert(1)>".getBytes())).hasStatus(HttpStatus.BAD_REQUEST);
        for (int i = 0; i < CatalogueService.MAX_IMAGES; i++) {
            addImage(id);
        }
        assertThat(upload(id, TestImages.jpeg(20, 20))).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void adminListShowsDraftsWithTheirStock() {
        var draft = create("Draft shirt", "Plain", "SHIRTS", 50_000);
        addVariant(draft, "M", "Blue", 2);
        addVariant(draft, "L", "Blue", 3);
        publish("Live shirt", "Plain", "SHIRTS", "M", "Blue", 1);

        var all = asAdmin(HttpMethod.GET, ADMIN).exchange();
        assertThat(this.<List<String>>read(all, "$.items[*].name")).containsExactly("Live shirt", "Draft shirt");
        var drafts = asAdmin(HttpMethod.GET, ADMIN + "?status=DRAFT&q=shirt").exchange();
        assertThat(this.<List<Integer>>read(drafts, "$.items[*].stock")).containsExactly(5);
    }

    // ---- helpers

    private String publish(String name, String description, String category, String size, String colour, int stock) {
        var id = create(name, description, category, 99_900);
        addVariant(id, size, colour, stock);
        addImage(id);
        assertThat(setStatus(id, "ACTIVE")).hasStatusOk();
        return id;
    }

    private String create(String name, String description, String category, long price) {
        var result = sendJson(HttpMethod.POST, ADMIN, """
                {"name": "%s", "description": "%s", "category": "%s", "pricePaise": %d}""".formatted(name, description, category, price));
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return read(result, "$.id");
    }

    private MvcTestResult update(String id, String name, int version) {
        return sendJson(HttpMethod.PUT, ADMIN + "/" + id, """
                {"version": %d, "details":
                  {"name": "%s", "description": "Plain", "category": "SHIRTS", "pricePaise": 50000}}""".formatted(version, name));
    }

    private MvcTestResult setStatus(String id, String status) {
        return sendJson(HttpMethod.PUT, ADMIN + "/" + id + "/status", "{\"status\": \"" + status + "\"}");
    }

    private String addVariant(String id, String size, String colour, int stock) {
        var result = postVariant(id, size, colour, stock);
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return read(result, "$.id");
    }

    private MvcTestResult postVariant(String id, String size, String colour, int stock) {
        return sendJson(HttpMethod.POST, ADMIN + "/" + id + "/variants", """
                {"size": "%s", "colour": "%s", "stock": %d}""".formatted(size, colour, stock));
    }

    private MvcTestResult changeStock(String variantId, int change) {
        return sendJson(HttpMethod.POST, ADMIN + "/variants/" + variantId + "/stock", "{\"change\": " + change + "}");
    }

    private MvcTestResult addImage(String id) {
        var result = upload(id, TestImages.jpeg(40, 30));
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return result;
    }

    private MvcTestResult upload(String id, byte[] file) {
        return mvc.post()
                .uri(ADMIN + "/" + id + "/images")
                .multipart()
                .file("file", file)
                .param("altText", "A folded shirt")
                .with(csrf())
                .with(user("admin").roles("ADMIN"))
                .exchange();
    }

    private MvcTestResult deleteImage(String id, String imageId) {
        return asAdmin(HttpMethod.DELETE, ADMIN + "/" + id + "/images/" + imageId)
                .exchange();
    }

    private MvcTestResult admin(String id) {
        return asAdmin(HttpMethod.GET, ADMIN + "/" + id).exchange();
    }

    private MvcTestResult shop(String query) {
        var request = mvc.get().uri(SHOP);
        for (var pair : query.isEmpty() ? new String[0] : query.substring(1).split("&")) {
            var parts = pair.split("=", 2);
            request.param(parts[0], parts[1]);
        }
        return request.exchange();
    }

    private List<String> names(String query) {
        return read(shop(query), "$.items[*].name");
    }

    private MvcTestResult sendJson(HttpMethod method, String path, String json) {
        return asAdmin(method, path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private MockMvcTester.MockMvcRequestBuilder asAdmin(HttpMethod method, String path) {
        return mvc.method(method).uri(path).with(csrf()).with(user("admin").roles("ADMIN"));
    }

    private <T> T read(MvcTestResult result, String path) {
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
