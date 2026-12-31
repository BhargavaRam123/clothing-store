package com.clothingstore.catalogue;

/** Only ACTIVE products are visible in the shop. Archiving keeps the record for past orders. */
enum ProductStatus {
    DRAFT,
    ACTIVE,
    ARCHIVED
}
