package com.raczkowski.app.images;

import com.raczkowski.app.exceptions.ErrorMessages;
import com.raczkowski.app.exceptions.ResponseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ImageServiceTest {
    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1};
    private static final byte[] WEBP = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};

    @TempDir
    Path directory;

    private ImageService imageService;

    @BeforeEach
    void setUp() {
        imageService = new ImageService(new LocalImageStorage(directory.resolve("images").toString()));
    }

    private MockMultipartFile file(byte[] data) {
        return new MockMultipartFile("file", "photo.jpg", "image/jpeg", data);
    }

    @Test
    void shouldSaveImageAndReadItBack() throws IOException {
        String url = imageService.upload(file(JPG));

        assertTrue(ImageService.isImageUrl(url));
        String name = url.substring(ImageService.IMAGES_PATH.length());
        assertArrayEquals(JPG, imageService.find(name).orElseThrow().getInputStream().readAllBytes());
    }

    @Test
    void shouldTakeExtensionFromContentNotFromName() throws IOException {
        assertTrue(imageService.upload(file(PNG)).endsWith(".png"));
        assertTrue(imageService.upload(file(WEBP)).endsWith(".webp"));
    }

    @Test
    void shouldRejectFileThatIsNotAnImage() {
        ResponseException exception = assertThrows(ResponseException.class,
                () -> imageService.upload(file("<svg onload=alert(1)>".getBytes())));
        assertEquals(ErrorMessages.IMAGE_WRONG_TYPE, exception.getMessage());
    }

    @Test
    void shouldRejectEmptyAndTooLargeFile() {
        assertThrows(ResponseException.class, () -> imageService.upload(file(new byte[0])));

        byte[] large = new byte[(int) ImageService.MAX_IMAGE_SIZE + 1];
        System.arraycopy(JPG, 0, large, 0, JPG.length);
        ResponseException exception = assertThrows(ResponseException.class, () -> imageService.upload(file(large)));
        assertEquals(ErrorMessages.IMAGE_TOO_LARGE, exception.getMessage());
    }

    @Test
    void shouldNotReadFilesOutsideTheDirectory() {
        assertTrue(imageService.find("../../application.yml").isEmpty());
        assertTrue(imageService.find("00000000-0000-0000-0000-000000000000.jpg").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new LocalImageStorage(directory.toString()).find("../x.jpg"));
    }

    @Test
    void shouldAcceptOnlyOwnImageUrls() {
        assertTrue(ImageService.isImageUrl("/api/v1/images/00000000-0000-0000-0000-000000000000.jpg"));
        assertFalse(ImageService.isImageUrl("https://example.com/a.jpg"));
        assertFalse(ImageService.isImageUrl("/api/v1/images/../articles/1.jpg"));
    }
}
