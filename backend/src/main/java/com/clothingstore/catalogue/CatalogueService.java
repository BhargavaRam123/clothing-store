package com.clothingstore.catalogue;

import com.clothingstore.shared.ConflictException;
import com.clothingstore.shared.NotFoundException;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CatalogueService {

    static final int MAX_IMAGES = 8;

    private final ProductRepository products;
    private final VariantRepository variants;
    private final ImageRepository images;
    private final ImageProcessor imageProcessor;
    private final ImageStorage imageStorage;

    CatalogueService(
            ProductRepository products,
            VariantRepository variants,
            ImageRepository images,
            ImageProcessor imageProcessor,
            ImageStorage imageStorage) {
        this.products = products;
        this.variants = variants;
        this.images = images;
        this.imageProcessor = imageProcessor;
        this.imageStorage = imageStorage;
    }

    Product create(ProductDetails details) {
        return products.save(new Product(details));
    }

    @Transactional
    Product update(UUID id, ProductDetails details, int expectedVersion) {
        var product = find(id);
        if (product.getVersion() != expectedVersion) {
            throw new ConflictException("Someone else changed this product. Reload it and try again.");
        }
        product.update(details);
        return products.saveAndFlush(product);
    }

    @Transactional
    Product changeStatus(UUID id, ProductStatus status) {
        var product = find(id);
        if (status == ProductStatus.ACTIVE && (!variants.existsByProductId(id) || images.countByProductId(id) == 0)) {
            throw new ConflictException("Add at least one size and one image before publishing.");
        }
        product.setStatus(status);
        return products.saveAndFlush(product);
    }

    ProductVariant addVariant(UUID productId, NewVariant variant) {
        find(productId);
        try {
            return variants.saveAndFlush(new ProductVariant(productId, variant));
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("This product already has that size and colour.");
        }
    }

    /** Not one transaction: a database connection should not wait while a file uploads. */
    ProductImage addImage(UUID productId, byte[] upload, String altText) {
        find(productId);
        int position = images.countByProductId(productId);
        if (position >= MAX_IMAGES) {
            throw new ConflictException("A product can have at most " + MAX_IMAGES + " images.");
        }
        var fileId = UUID.randomUUID();
        // File first: if the second step fails we have an unused file, not a broken picture in the shop.
        imageStorage.save(fileId, imageProcessor.toWebJpeg(upload));
        return images.save(new ProductImage(productId, fileId, altText, position));
    }

    void deleteImage(UUID productId, UUID imageId) {
        var image = images.findByProductIdOrderByPositionAscIdAsc(productId).stream()
                .filter(candidate -> candidate.getId().equals(imageId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Image"));
        if (find(productId).getStatus() == ProductStatus.ACTIVE && images.countByProductId(productId) == 1) {
            throw new ConflictException("A product in the shop needs an image. Add another one first.");
        }
        images.delete(image);
        imageStorage.delete(image.getFileId());
    }

    Product find(UUID id) {
        return products.findById(id).orElseThrow(() -> new NotFoundException("Product"));
    }
}
