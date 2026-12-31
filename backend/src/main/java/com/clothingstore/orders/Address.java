package com.clothingstore.orders;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A delivery address in India. */
record Address(
        @NotBlank @Size(max = 100) @Pattern(regexp = Address.PRINTABLE)
        String recipient,

        @NotNull @Pattern(regexp = "[6-9]\\d{9}", message = "must be a 10-digit Indian mobile number")
        String phone,

        @NotBlank @Size(max = 200) @Pattern(regexp = Address.PRINTABLE)
        String line1,

        @NotNull @Size(max = 200) @Pattern(regexp = Address.PRINTABLE)
        String line2,

        @NotBlank @Size(max = 100) @Pattern(regexp = Address.PRINTABLE)
        String city,

        @NotBlank @Size(max = 60) @Pattern(regexp = Address.PRINTABLE)
        String state,

        @NotNull @Pattern(regexp = "[1-9]\\d{5}", message = "must be a 6-digit PIN code")
        String pincode) {

    static final String PRINTABLE = "[^\\p{Cntrl}]*";

    /** Leaves personal details out of logs. */
    @Override
    public String toString() {
        return "Address[pincode=" + pincode + "]";
    }
}
