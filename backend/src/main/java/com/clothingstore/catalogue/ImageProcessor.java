package com.clothingstore.catalogue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import javax.imageio.ImageIO;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.stereotype.Component;

/**
 * Redraws every upload as a new JPEG. That proves it really is an image, drops anything hidden in the
 * file, and removes metadata such as the GPS position phones add to photos.
 */
@Component
class ImageProcessor {

    static final int MAX_SIDE = 1600;
    private static final long MAX_PIXELS = 40_000_000;
    private static final Set<String> FORMATS = Set.of("jpeg", "png");

    static {
        // Makes Thumbnailator skip pixels while reading large photos. Unpacking 40 megapixels in full
        // needs more memory than a small server has.
        System.setProperty("thumbnailator.conserveMemoryWorkaround", "true");
    }

    /** One at a time: an unpacked photo can take 100 MB, and small servers have little memory. */
    private final ReentrantLock oneAtATime = new ReentrantLock();

    byte[] toWebJpeg(byte[] upload) {
        oneAtATime.lock();
        try {
            var side = Math.min(MAX_SIDE, longestSide(upload));
            var output = new ByteArrayOutputStream();
            Thumbnails.of(new ByteArrayInputStream(upload)) // Also turns phone photos the right way up.
                    .size(side, side)
                    .addFilter(ImageProcessor::onWhite)
                    .outputFormat("jpg")
                    .outputQuality(0.85)
                    .toOutputStream(output);
            return output.toByteArray();
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException e) {
            throw new InvalidImageException("This image is damaged. Please try another file.");
        } finally {
            oneAtATime.unlock();
        }
    }

    /** Checks the size from the header, because a tiny file can unpack into gigabytes. */
    private static int longestSide(byte[] upload) throws IOException {
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(upload))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new InvalidImageException("Please upload a JPEG or PNG image.");
            }
            var reader = readers.next();
            try {
                if (!FORMATS.contains(reader.getFormatName().toLowerCase(Locale.ROOT))) {
                    throw new InvalidImageException("Please upload a JPEG or PNG image.");
                }
                reader.setInput(input);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if ((long) width * height > MAX_PIXELS) {
                    throw new InvalidImageException("This image is too large. The limit is 40 megapixels.");
                }
                return Math.max(width, height);
            } finally {
                reader.dispose();
            }
        }
    }

    /** JPEG has no transparency; without this, transparent areas would turn black. */
    private static BufferedImage onWhite(BufferedImage image) {
        var result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        var graphics = result.createGraphics();
        graphics.drawImage(image, 0, 0, Color.WHITE, null);
        graphics.dispose();
        return result;
    }
}
