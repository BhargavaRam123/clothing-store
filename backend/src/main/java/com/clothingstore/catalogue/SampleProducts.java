package com.clothingstore.catalogue;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * One-time command that publishes the sample products from a folder and then stops. It only exists when
 * STORE_SETUP_SAMPLES_FOLDER is set. Products whose name is already in use are skipped, so it is safe to
 * run again.
 */
@Component
@ConditionalOnProperty("store.setup.samples.folder")
class SampleProducts implements ApplicationRunner {

    record Sample(
            @NotNull @Valid ProductDetails details,
            @NotBlank String image,
            @NotBlank String altText,
            @NotEmpty List<@Valid NewVariant> variants) {}

    private static final Logger log = LoggerFactory.getLogger(SampleProducts.class);

    private final CatalogueService catalogue;
    private final ProductRepository products;
    private final Validator validator;
    private final JsonMapper json;
    private final ConfigurableApplicationContext context;
    private final Path folder;

    SampleProducts(
            CatalogueService catalogue,
            ProductRepository products,
            Validator validator,
            JsonMapper json,
            ConfigurableApplicationContext context,
            @Value("${store.setup.samples.folder}") Path folder) {
        this.catalogue = catalogue;
        this.products = products;
        this.validator = validator;
        this.json = json;
        this.context = context;
        this.folder = folder;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        var samples = List.of(json.readValue(Files.readAllBytes(folder.resolve("products.json")), Sample[].class));
        for (var sample : samples) {
            var violations = validator.validate(sample);
            if (!violations.isEmpty()) {
                throw new ConstraintViolationException(violations);
            }
        }
        int added = 0;
        // The shop shows the newest first, so adding in reverse keeps the order of the file.
        for (var sample : samples.reversed()) {
            if (!products.existsByName(sample.details().name())) {
                publish(sample);
                added++;
            }
        }
        log.info("Sample products added: {}, already there: {}", added, samples.size() - added);
        context.close();
    }

    private void publish(Sample sample) throws IOException {
        var id = catalogue.create(sample.details()).getId();
        for (var variant : sample.variants()) {
            catalogue.addVariant(id, variant);
        }
        catalogue.addImage(id, Files.readAllBytes(folder.resolve(sample.image())), sample.altText());
        catalogue.changeStatus(id, ProductStatus.ACTIVE);
    }
}
