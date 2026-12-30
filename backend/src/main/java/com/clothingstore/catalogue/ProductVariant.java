package com.clothingstore.catalogue;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.util.Locale;
import java.util.UUID;

/** One size and colour of a product, with its own stock. */
@Entity
class ProductVariant {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID productId;
    private String size;
    private String colour;

    /** Set once here; later changes go through {@link StockRepository} so they cannot overwrite a sale. */
    @Column(updatable = false)
    private int stock;

    protected ProductVariant() {}

    ProductVariant(UUID productId, NewVariant variant) {
        this.productId = productId;
        this.size = variant.size().toUpperCase(Locale.ROOT);
        this.colour = variant.colour().strip();
        this.stock = variant.stock();
    }

    UUID getId() {
        return id;
    }

    String getSize() {
        return size;
    }

    String getColour() {
        return colour;
    }

    int getStock() {
        return stock;
    }
}
