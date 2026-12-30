package com.clothingstore.catalogue;

import com.clothingstore.catalogue.ProductSearch.AdminRow;
import com.clothingstore.catalogue.ProductSearch.Page;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Everything under /api/v1/admin/ needs the admin role; see SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/products")
class AdminProductController {

    record ProductUpdate(
            @NotNull @Valid ProductDetails details, @NotNull Integer version) {}

    record StatusChange(@NotNull ProductStatus status) {}

    record StockChange(@NotNull @Min(-100_000) @Max(100_000) Integer change) {}

    record StockView(int stock) {}

    record ImageView(UUID id, String url, String alt) {}

    record VariantView(UUID id, String size, String colour, int stock) {}

    record ProductView(
            UUID id,
            String slug,
            String name,
            String description,
            Category category,
            long pricePaise,
            ProductStatus status,
            int version,
            List<ImageView> images,
            List<VariantView> variants) {}

    private final CatalogueService catalogue;
    private final ProductSearch search;
    private final StockRepository stock;
    private final VariantRepository variants;
    private final ImageRepository images;

    AdminProductController(
            CatalogueService catalogue,
            ProductSearch search,
            StockRepository stock,
            VariantRepository variants,
            ImageRepository images) {
        this.catalogue = catalogue;
        this.search = search;
        this.stock = stock;
        this.variants = variants;
        this.images = images;
    }

    @GetMapping
    Page<AdminRow> list(
            @RequestParam(required = false) @Size(max = 100) @Pattern(regexp = ProductController.PRINTABLE) String q,
            @RequestParam(required = false) ProductStatus status,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int pageSize) {
        return search.admin(q, status, page, pageSize);
    }

    @GetMapping("/{id}")
    ProductView product(@PathVariable UUID id) {
        return view(catalogue.find(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ProductView create(@Valid @RequestBody ProductDetails details) {
        return view(catalogue.create(details));
    }

    @PutMapping("/{id}")
    ProductView update(@PathVariable UUID id, @Valid @RequestBody ProductUpdate update) {
        return view(catalogue.update(id, update.details(), update.version()));
    }

    @PutMapping("/{id}/status")
    ProductView changeStatus(@PathVariable UUID id, @Valid @RequestBody StatusChange change) {
        return view(catalogue.changeStatus(id, change.status()));
    }

    @PostMapping("/{id}/variants")
    @ResponseStatus(HttpStatus.CREATED)
    VariantView addVariant(@PathVariable UUID id, @Valid @RequestBody NewVariant variant) {
        return view(catalogue.addVariant(id, variant));
    }

    @PostMapping("/variants/{variantId}/stock")
    StockView changeStock(@PathVariable UUID variantId, @Valid @RequestBody StockChange change) {
        return new StockView(stock.change(variantId, change.change()));
    }

    @PostMapping(path = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    ImageView addImage(
            @PathVariable UUID id,
            @RequestParam MultipartFile file,
            @RequestParam @NotBlank @Size(max = 200) @Pattern(regexp = ProductController.PRINTABLE) String altText)
            throws IOException {
        return view(catalogue.addImage(id, file.getBytes(), altText));
    }

    @DeleteMapping("/{id}/images/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteImage(@PathVariable UUID id, @PathVariable UUID imageId) {
        catalogue.deleteImage(id, imageId);
    }

    private ProductView view(Product product) {
        var id = product.getId();
        return new ProductView(
                id,
                product.getSlug(),
                product.getName(),
                product.getDescription(),
                product.getCategory(),
                product.getPricePaise(),
                product.getStatus(),
                product.getVersion(),
                images.findByProductIdOrderByPositionAscIdAsc(id).stream()
                        .map(AdminProductController::view)
                        .toList(),
                variants.findByProductIdOrderByColourAscSizeAsc(id).stream()
                        .map(AdminProductController::view)
                        .toList());
    }

    private static ImageView view(ProductImage image) {
        return new ImageView(image.getId(), ImageController.url(image.getFileId()), image.getAltText());
    }

    private static VariantView view(ProductVariant variant) {
        return new VariantView(variant.getId(), variant.getSize(), variant.getColour(), variant.getStock());
    }
}
