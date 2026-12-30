package com.clothingstore.catalogue;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import java.util.UUID;

@Entity
class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String slug;
    private String name;
    private String description;

    @Enumerated(EnumType.STRING)
    private Category category;

    private long pricePaise;

    @Enumerated(EnumType.STRING)
    private ProductStatus status = ProductStatus.DRAFT;

    /** Lets us notice when two admins edit the same product at once. */
    @Version
    private int version;

    protected Product() {}

    Product(ProductDetails details) {
        this.slug = Slugs.unique(details.name());
        update(details);
    }

    /** The slug stays the same when the name changes, so existing links keep working. */
    final void update(ProductDetails details) {
        this.name = details.name().strip();
        this.description = details.description().strip();
        this.category = details.category();
        this.pricePaise = details.pricePaise();
    }

    void setStatus(ProductStatus status) {
        this.status = status;
    }

    UUID getId() {
        return id;
    }

    String getSlug() {
        return slug;
    }

    String getName() {
        return name;
    }

    String getDescription() {
        return description;
    }

    Category getCategory() {
        return category;
    }

    long getPricePaise() {
        return pricePaise;
    }

    ProductStatus getStatus() {
        return status;
    }

    int getVersion() {
        return version;
    }
}
