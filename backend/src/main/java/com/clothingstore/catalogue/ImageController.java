package com.clothingstore.catalogue;

import com.clothingstore.shared.NotFoundException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ImageController {

    private static final String PATH = "/api/v1/images/";

    private final ImageStorage storage;

    ImageController(ImageStorage storage) {
        this.storage = storage;
    }

    static String url(UUID fileId) {
        return fileId == null ? null : PATH + fileId;
    }

    /** A file never changes under its ID, so browsers and CDNs may keep it for a year. */
    @GetMapping(PATH + "{fileId}")
    ResponseEntity<byte[]> image(@PathVariable UUID fileId) {
        var jpeg = storage.load(fileId).orElseThrow(() -> new NotFoundException("Image"));
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(
                        CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .body(jpeg);
    }
}
