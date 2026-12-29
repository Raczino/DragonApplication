package com.raczkowski.app.images;

import com.raczkowski.app.exceptions.ErrorMessages;
import com.raczkowski.app.exceptions.ResponseException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ImageService {
    public static final String IMAGES_PATH = "/api/v1/images/";
    public static final long MAX_IMAGE_SIZE = 5 * 1024 * 1024;

    private static final Pattern NAME = Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.(jpg|png|webp)");

    private final ImageStorage imageStorage;

    public String upload(MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new ResponseException(ErrorMessages.IMAGE_IS_EMPTY);
        }
        if (file.getSize() > MAX_IMAGE_SIZE) {
            throw new ResponseException(ErrorMessages.IMAGE_TOO_LARGE);
        }

        byte[] data = file.getBytes();
        ImageType type = ImageType.detect(data)
                .orElseThrow(() -> new ResponseException(ErrorMessages.IMAGE_WRONG_TYPE));

        String name = UUID.randomUUID() + "." + type.getExtension();
        imageStorage.save(name, data);
        return IMAGES_PATH + name;
    }

    public Optional<Resource> find(String name) {
        return NAME.matcher(name).matches() ? imageStorage.find(name) : Optional.empty();
    }

    public static boolean isImageUrl(String url) {
        return url.startsWith(IMAGES_PATH) && NAME.matcher(url.substring(IMAGES_PATH.length())).matches();
    }
}
