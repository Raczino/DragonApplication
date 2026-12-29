package com.raczkowski.app.images;

import org.springframework.core.io.Resource;

import java.io.IOException;
import java.util.Optional;

/**
 * Where image files are kept. A cloud storage (for example S3) only needs another implementation of this interface.
 */
public interface ImageStorage {
    void save(String name, byte[] data) throws IOException;

    Optional<Resource> find(String name);
}
