package com.clothingstore.catalogue;

import com.clothingstore.catalogue.ProductSearch.Card;
import com.clothingstore.catalogue.ProductSearch.Filters;
import com.clothingstore.catalogue.ProductSearch.Page;
import com.clothingstore.shared.NotFoundException;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What every visitor can see. Exact stock numbers stay private. */
@RestController
@RequestMapping("/api/v1/products")
class ProductController {

    static final String PRINTABLE = "[^\\p{Cntrl}]*"; // PostgreSQL cannot store or compare NUL characters.

    record ImageView(String url, String alt) {}

    record VariantView(UUID id, String size, String colour, boolean inStock) {}

    record ProductView(
            String slug,
            String name,
            String description,
            Category category,
            long pricePaise,
            List<ImageView> images,
            List<VariantView> variants) {}

    private final ProductSearch search;
    private final ProductRepository products;
    private final VariantRepository variants;
    private final ImageRepository images;

    ProductController(
            ProductSearch search, ProductRepository products, VariantRepository variants, ImageRepository images) {
        this.search = search;
        this.products = products;
        this.variants = variants;
        this.images = images;
    }

    @GetMapping
    Page<Card> list(
            @RequestParam(required = false) @Size(max = 100) @Pattern(regexp = PRINTABLE) String q,
            @RequestParam(required = false) Category category,
            @RequestParam(required = false) @Size(max = 10) @Pattern(regexp = PRINTABLE) String size,
            @RequestParam(required = false) @Size(max = 30) @Pattern(regexp = PRINTABLE) String colour,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page,
            @RequestParam(defaultValue = "24") @Min(1) @Max(60) int pageSize) {
        return search.shop(new ProductSearch.Query(q, category, size, colour), page, pageSize);
    }

    @GetMapping("/filters")
    Filters filters() {
        return search.filters();
    }

    @GetMapping("/{slug}")
    ProductView product(@PathVariable @Size(max = 160) @Pattern(regexp = "[a-z0-9-]+") String slug) {
        var product = products.findBySlugAndStatus(slug, ProductStatus.ACTIVE)
                .orElseThrow(() -> new NotFoundException("Product"));
        return new ProductView(
                product.getSlug(),
                product.getName(),
                product.getDescription(),
                product.getCategory(),
                product.getPricePaise(),
                images.findByProductIdOrderByPositionAscIdAsc(product.getId()).stream()
                        .map(image -> new ImageView(ImageController.url(image.getFileId()), image.getAltText()))
                        .toList(),
                variants.findByProductIdOrderByColourAscSizeAsc(product.getId()).stream()
                        .map(variant -> new VariantView(
                                variant.getId(), variant.getSize(), variant.getColour(), variant.getStock() > 0))
                        .toList());
    }
}
