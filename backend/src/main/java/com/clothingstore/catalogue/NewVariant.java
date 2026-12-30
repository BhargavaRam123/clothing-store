package com.clothingstore.catalogue;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

record NewVariant(
        @NotNull @Pattern(regexp = "[A-Za-z0-9]{1,10}", message = "must be 1 to 10 letters or digits")
        String size,

        @NotNull @Pattern(regexp = "[\\p{L}\\p{M}][\\p{L}\\p{M} -]{0,29}", message = "must be 1 to 30 letters")
        String colour,

        @NotNull @Min(0) @Max(100_000) Integer stock) {}
