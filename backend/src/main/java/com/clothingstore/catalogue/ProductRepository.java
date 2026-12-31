package com.clothingstore.catalogue;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ProductRepository extends JpaRepository<Product, UUID> {

    Optional<Product> findBySlugAndStatus(String slug, ProductStatus status);

    boolean existsByName(String name);
}
