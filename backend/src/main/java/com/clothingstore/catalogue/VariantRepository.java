package com.clothingstore.catalogue;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface VariantRepository extends JpaRepository<ProductVariant, UUID> {

    List<ProductVariant> findByProductIdOrderByColourAscSizeAsc(UUID productId);

    boolean existsByProductId(UUID productId);
}
