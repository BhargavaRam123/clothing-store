package com.clothingstore.catalogue;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Prices are whole paise, never decimals, so no rounding errors can creep in. */
record ProductDetails(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 4000) String description,
        @NotNull Category category,
        @NotNull @Min(100) @Max(100_000_000) Long pricePaise) {}
