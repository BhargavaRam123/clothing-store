package com.clothingstore.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;

class ImageProcessorTest {

    private final ImageProcessor processor = new ImageProcessor();

    @Test
    void shrinksLargePhotosAndKeepsTheirShape() throws IOException {
        var result = TestImages.read(processor.toWebJpeg(TestImages.jpeg(3200, 2400)));
        assertThat(result.getWidth()).isEqualTo(1600);
        assertThat(result.getHeight()).isEqualTo(1200);
    }

    @Test
    void acceptsTheLargestAllowedPhoto() throws IOException {
        var result = TestImages.read(processor.toWebJpeg(TestImages.jpeg(7300, 5470)));
        assertThat(result.getWidth()).isEqualTo(1600);
        assertThat(result.getHeight()).isBetween(1198, 1200);
    }

    @Test
    void doesNotEnlargeSmallImages() throws IOException {
        var result = TestImages.read(processor.toWebJpeg(TestImages.jpeg(300, 200)));
        assertThat(result.getWidth()).isEqualTo(300);
        assertThat(result.getHeight()).isEqualTo(200);
    }

    @Test
    void transparentAreasBecomeWhite() throws IOException {
        var png = TestImages.halfRed("png", 200, 100, BufferedImage.TYPE_INT_ARGB);
        var result = TestImages.read(processor.toWebJpeg(png));
        var right = new Color(result.getRGB(180, 50));
        assertThat(right.getRed()).isGreaterThan(245);
        assertThat(right.getGreen()).isGreaterThan(245);
        assertThat(right.getBlue()).isGreaterThan(245);
    }

    @Test
    void turnsPhonePhotosUprightAndRemovesTheirMetadata() throws IOException {
        var photo = withExif(TestImages.jpeg(400, 200));
        assertThat(contains(photo, "GPS-SECRET")).isTrue();

        var result = processor.toWebJpeg(photo);
        assertThat(contains(result, "GPS-SECRET")).isFalse();
        assertThat(contains(result, "Exif")).isFalse();
        assertThat(TestImages.read(result).getWidth()).isEqualTo(200);
        assertThat(TestImages.read(result).getHeight()).isEqualTo(400);
    }

    @Test
    void dropsContentHiddenAfterTheImage() throws IOException {
        var output = new ByteArrayOutputStream();
        output.write(TestImages.jpeg(100, 100));
        output.write("<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));
        assertThat(contains(processor.toWebJpeg(output.toByteArray()), "<script>"))
                .isFalse();
    }

    @Test
    void refusesFilesThatAreNotJpegOrPng() {
        var gif = TestImages.halfRed("gif", 10, 10, BufferedImage.TYPE_INT_RGB);
        var html = "<html></html>".getBytes(StandardCharsets.UTF_8);
        for (var file : new byte[][] {gif, html, {}}) {
            assertThatThrownBy(() -> processor.toWebJpeg(file))
                    .isInstanceOf(InvalidImageException.class)
                    .hasMessageContaining("JPEG or PNG");
        }
    }

    @Test
    void refusesDamagedImages() {
        var png = TestImages.halfRed("png", 200, 200, BufferedImage.TYPE_INT_RGB);
        assertThatThrownBy(() -> processor.toWebJpeg(Arrays.copyOf(png, 60))).isInstanceOf(InvalidImageException.class);
    }

    @Test
    void refusesHugeImagesBeforeUnpackingThem() {
        assertThatThrownBy(() -> processor.toWebJpeg(pngHeader(50_000, 50_000)))
                .isInstanceOf(InvalidImageException.class)
                .hasMessageContaining("too large");
    }

    /** A valid PNG start that claims these dimensions, without any picture data. */
    private static byte[] pngHeader(int width, int height) {
        var header = ByteBuffer.allocate(17)
                .put("IHDR".getBytes(StandardCharsets.US_ASCII))
                .putInt(width)
                .putInt(height)
                .put(new byte[] {8, 2, 0, 0, 0})
                .array();
        var crc = new CRC32();
        crc.update(header);
        return ByteBuffer.allocate(33)
                .put(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'})
                .putInt(13)
                .put(header)
                .putInt((int) crc.getValue())
                .array();
    }

    /** Adds the metadata block a phone writes: "rotate by 90 degrees", then some private text. */
    private static byte[] withExif(byte[] jpeg) {
        var privateText = "GPS-SECRET".getBytes(StandardCharsets.US_ASCII);
        var tiff = ByteBuffer.allocate(26 + privateText.length)
                .put(new byte[] {'M', 'M', 0, 42, 0, 0, 0, 8})
                .putShort((short) 1) // one entry
                .putShort((short) 0x0112) // orientation
                .putShort((short) 3) // stored as a short
                .putInt(1)
                .putShort((short) 6) // rotate 90 degrees clockwise
                .putShort((short) 0)
                .putInt(0) // no further directory
                .put(privateText)
                .array();
        return ByteBuffer.allocate(jpeg.length + tiff.length + 10)
                .put(jpeg, 0, 2)
                .put(new byte[] {(byte) 0xff, (byte) 0xe1})
                .putShort((short) (tiff.length + 8))
                .put(new byte[] {'E', 'x', 'i', 'f', 0, 0})
                .put(tiff)
                .put(jpeg, 2, jpeg.length - 2)
                .array();
    }

    private static boolean contains(byte[] file, String text) {
        return new String(file, StandardCharsets.ISO_8859_1).contains(text);
    }
}
