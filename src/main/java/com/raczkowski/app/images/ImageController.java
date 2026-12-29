package com.raczkowski.app.images;

import com.raczkowski.app.exceptions.ApiException;
import com.raczkowski.app.exceptions.ErrorMessages;
import com.raczkowski.app.exceptions.ResponseException;
import lombok.AllArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

@RestController
@RequestMapping("/api/v1/images")
@AllArgsConstructor
public class ImageController {
    private final ImageService imageService;

    @PostMapping
    ResponseEntity<ImageDto> upload(@RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(new ImageDto(imageService.upload(file)));
    }

    @GetMapping("/{name}")
    ResponseEntity<Resource> get(@PathVariable String name) {
        return imageService.find(name)
                .map(image -> ResponseEntity.ok()
                        .contentType(ImageType.fromName(name).orElseThrow().getMediaType())
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic())
                        .body(image))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // GlobalExceptionHandler would turn these into a 500 without the reason.
    @ExceptionHandler(ResponseException.class)
    ResponseEntity<ApiException> handleWrongImage(ResponseException exception) {
        return badRequest(exception.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiException> handleTooLarge() {
        return badRequest(ErrorMessages.IMAGE_TOO_LARGE);
    }

    private ResponseEntity<ApiException> badRequest(String message) {
        return ResponseEntity.badRequest()
                .body(new ApiException(HttpStatus.BAD_REQUEST.value(), message, ZonedDateTime.now(ZoneOffset.UTC)));
    }
}
