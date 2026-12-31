package com.clothingstore.catalogue;

import jakarta.validation.constraints.NotBlank;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** The endpoint and keys are only needed outside AWS; on AWS the server's role is used. */
@Validated
@ConfigurationProperties("store.images")
record ImageStorageProperties(
        @NotBlank String bucket, @NotBlank String region, URI endpoint, String accessKey, String secretKey) {

    @Override
    public String toString() {
        return "ImageStorageProperties[bucket=" + bucket + ", region=" + region + ", endpoint=" + endpoint + "]";
    }
}
