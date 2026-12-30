package com.clothingstore.catalogue;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.util.UUID;

@Entity
class ProductImage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID productId;
    private UUID fileId;
    private String altText;
    private int position;

    protected ProductImage() {}

    ProductImage(UUID productId, UUID fileId, String altText, int position) {
        this.productId = productId;
        this.fileId = fileId;
        this.altText = altText;
        this.position = position;
    }

    UUID getId() {
        return id;
    }

    UUID getFileId() {
        return fileId;
    }

    String getAltText() {
        return altText;
    }
}
