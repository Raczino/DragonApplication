package com.raczkowski.app.images;

import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

public enum ImageType {
    JPG("jpg", MediaType.IMAGE_JPEG),
    PNG("png", MediaType.IMAGE_PNG),
    WEBP("webp", MediaType.parseMediaType("image/webp"));

    private static final byte[] JPG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] RIFF = "RIFF".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] WEBP_MARK = "WEBP".getBytes(StandardCharsets.US_ASCII);

    private final String extension;
    private final MediaType mediaType;

    ImageType(String extension, MediaType mediaType) {
        this.extension = extension;
        this.mediaType = mediaType;
    }

    public String getExtension() {
        return extension;
    }

    public MediaType getMediaType() {
        return mediaType;
    }

    /**
     * Reads the type from the first bytes, because the file name and the declared type can be anything.
     */
    public static Optional<ImageType> detect(byte[] data) {
        if (hasBytes(data, 0, JPG_SIGNATURE)) return Optional.of(JPG);
        if (hasBytes(data, 0, PNG_SIGNATURE)) return Optional.of(PNG);
        if (hasBytes(data, 0, RIFF) && hasBytes(data, 8, WEBP_MARK)) return Optional.of(WEBP);
        return Optional.empty();
    }

    public static Optional<ImageType> fromName(String name) {
        return Arrays.stream(values()).filter(type -> name.endsWith("." + type.extension)).findFirst();
    }

    private static boolean hasBytes(byte[] data, int offset, byte[] expected) {
        return data.length >= offset + expected.length
                && Arrays.equals(data, offset, offset + expected.length, expected, 0, expected.length);
    }
}
