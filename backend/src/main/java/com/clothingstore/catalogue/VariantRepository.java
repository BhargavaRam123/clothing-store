package com.clothingstore.catalogue;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface VariantRepository extends JpaRepository<ProductVariant, UUID> {

    List<ProductVariant> findByProductId(UUID productId);

    /** By colour, then from the smallest size to the largest. */
    default List<ProductVariant> findSorted(UUID productId) {
        return findByProductId(productId).stream()
                .sorted(Comparator.comparing(ProductVariant::getColour)
                        .thenComparing(ProductVariant::getSize, SizeOrder.NATURAL))
                .toList();
    }

    boolean existsByProductId(UUID productId);
}
