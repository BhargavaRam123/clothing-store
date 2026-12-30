package com.clothingstore.catalogue;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

/** Files in any S3-compatible service. The bucket stays private; visitors get images through the app. */
@Component
class ImageStorage {

    private final S3Client s3;
    private final String bucket;

    ImageStorage(S3Client s3, ImageStorageProperties properties) {
        this.s3 = s3;
        this.bucket = properties.bucket();
    }

    void save(UUID fileId, byte[] jpeg) {
        s3.putObject(put -> put.bucket(bucket).key(key(fileId)).contentType("image/jpeg"), RequestBody.fromBytes(jpeg));
    }

    Optional<byte[]> load(UUID fileId) {
        try {
            return Optional.of(s3.getObjectAsBytes(get -> get.bucket(bucket).key(key(fileId)))
                    .asByteArray());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        }
    }

    void delete(UUID fileId) {
        s3.deleteObject(delete -> delete.bucket(bucket).key(key(fileId)));
    }

    private static String key(UUID fileId) {
        return "products/" + fileId + ".jpg";
    }
}
