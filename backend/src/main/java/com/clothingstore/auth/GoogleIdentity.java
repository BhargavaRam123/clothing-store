package com.clothingstore.auth;

import java.util.Locale;

/**
 * Who Google says this is.
 *
 * @param subject Google's permanent ID for the person
 * @param hostedDomain set for company accounts that Google manages
 */
record GoogleIdentity(String subject, String email, boolean emailVerified, String hostedDomain, String name) {

    /**
     * Whether Google itself controls this mailbox. For other addresses "verified" only means that it was
     * checked at some point in the past, and the mailbox may belong to somebody else by now.
     */
    boolean ownsMailbox() {
        return emailVerified
                && (email.toLowerCase(Locale.ROOT).endsWith("@gmail.com")
                        || (hostedDomain != null && !hostedDomain.isBlank()));
    }

    /** Names from outside follow no rules, so make them fit ours. */
    String displayName() {
        var cleaned = name == null ? "" : name.replaceAll("\\p{Cntrl}", " ").strip();
        if (cleaned.isEmpty()) {
            cleaned = email.substring(0, email.indexOf('@'));
        }
        return cleaned.length() <= 100 ? cleaned : cleaned.substring(0, 100).strip();
    }
}
