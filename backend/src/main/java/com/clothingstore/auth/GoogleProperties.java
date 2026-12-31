package com.clothingstore.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Google login is off until both the client ID and the secret are set. */
@ConfigurationProperties("store.google")
record GoogleProperties(
        @DefaultValue("") String clientId,
        @DefaultValue("") String clientSecret,

        @DefaultValue("https://accounts.google.com/o/oauth2/v2/auth")
        String authorizationUri,

        @DefaultValue("https://oauth2.googleapis.com/token") String tokenUri,

        @DefaultValue("https://www.googleapis.com/oauth2/v3/certs")
        String keysUri,

        @DefaultValue("https://accounts.google.com") String issuer) {

    boolean configured() {
        return !clientId.isBlank() && !clientSecret.isBlank();
    }

    @Override
    public String toString() {
        return "GoogleProperties[configured=" + configured() + "]";
    }
}
