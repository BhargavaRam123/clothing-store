package com.clothingstore.auth;

import java.util.UUID;

/** The signed-in person, for use with {@code @AuthenticationPrincipal} in other modules. */
public interface SignedIn {

    UUID getId();
}
