package com.clothingstore.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.clothingstore.IntegrationTest;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class SampleProductsIT {

    private static final Path REAL_SAMPLES = Path.of("../samples");

    @Autowired
    private CatalogueService catalogue;

    @Autowired
    private ProductRepository products;

    @Autowired
    private ProductSearch search;

    @Autowired
    private Validator validator;

    @Autowired
    private JsonMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    private final ConfigurableApplicationContext context = mock();

    @BeforeEach
    @AfterEach
    void emptyCatalogue() {
        jdbc.update("delete from product_image");
        jdbc.update("delete from product_variant");
        jdbc.update("delete from product");
    }

    @Test
    void publishesTheRealSamplesOnceInTheOrderOfTheFile() throws Exception {
        samples(REAL_SAMPLES).run(null);
        samples(REAL_SAMPLES).run(null);

        var shop = search.shop(new ProductSearch.Query(null, null, null, null), 0, 60);
        assertThat(shop.totalItems()).isEqualTo(15);
        assertThat(shop.items().getFirst().name()).isEqualTo("Floral Maxi Dress");
        assertThat(shop.items()).allSatisfy(card -> {
            assertThat(card.inStock()).isTrue();
            assertThat(card.imageUrl()).isNotNull();
        });
        verify(context, times(2)).close();
    }

    @Test
    void checksEverythingBeforeAddingAnything(@TempDir Path folder) throws Exception {
        Files.writeString(folder.resolve("products.json"), """
                [{"details": {"name": "Good", "description": "x", "category": "SHIRTS", "pricePaise": 50000},
                  "image": "a.jpg", "altText": "x", "variants": [{"size": "M", "colour": "Blue", "stock": 1}]},
                 {"details": {"name": "Free", "description": "x", "category": "SHIRTS", "pricePaise": 0},
                  "image": "a.jpg", "altText": "x", "variants": [{"size": "M", "colour": "Blue", "stock": 1}]}]""");
        assertThatThrownBy(() -> samples(folder).run(null)).isInstanceOf(ConstraintViolationException.class);
        assertThat(products.count()).isZero();
        verify(context, never()).close();
    }

    private SampleProducts samples(Path folder) {
        return new SampleProducts(catalogue, products, validator, json, context, folder);
    }
}
