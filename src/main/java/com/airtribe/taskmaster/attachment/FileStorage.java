package com.airtribe.taskmaster.attachment;

import com.airtribe.taskmaster.config.AppProperties;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

// Saves files on local disk under a random UUID name, never the user's filename.
@Component
public class FileStorage {

    private static final Logger log = LoggerFactory.getLogger(FileStorage.class);
    private static final Pattern KEY = Pattern.compile("^[0-9a-f-]{36}$");

    private final Path root;

    public FileStorage(AppProperties properties) {
        this.root = Path.of(properties.storage().dir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create storage directory " + root, e);
        }
        log.info("Attachment storage directory: {}", root);
    }

    public String store(InputStream content) {
        String key = UUID.randomUUID().toString();
        try (content) {
            Files.copy(content, resolve(key), StandardCopyOption.REPLACE_EXISTING);
            return key;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to store attachment", e);
        }
    }

    public Resource load(String key) {
        Path path = resolve(key);
        if (!Files.isReadable(path)) {
            throw new UncheckedIOException(new IOException("Attachment content missing for key " + key));
        }
        return new PathResource(path);
    }

    public void deleteQuietly(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Could not delete attachment file {}: {}", key, e.getMessage());
        }
    }

    private Path resolve(String key) {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return root.resolve(key);
    }
}
