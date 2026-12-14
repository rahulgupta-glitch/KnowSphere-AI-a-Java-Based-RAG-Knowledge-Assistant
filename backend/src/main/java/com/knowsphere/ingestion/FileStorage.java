package com.knowsphere.ingestion;

import com.knowsphere.config.AppProperties;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Stores original files under server-generated keys. Client file names never touch the file system. */
@Component
public class FileStorage {
    private static final Pattern KEY = Pattern.compile("^[a-f0-9-]{36}\\.(pdf|docx|txt)$");
    private final Path root;

    public FileStorage(AppProperties props) { this.root = Paths.get(props.storage().dir()).toAbsolutePath().normalize(); }

    @PostConstruct
    void init() {
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create storage directory", e);
        }
    }

    public String save(java.util.UUID id, DocType type, byte[] data) {
        String key = id + "." + type.extension();
        try {
            Files.write(resolve(key), data);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot store file", e);
        }
        return key;
    }

    public Path resolve(String key) {
        if (!KEY.matcher(key).matches()) throw new IllegalArgumentException("Invalid storage key");
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("Invalid storage key");
        return p;
    }

    public void deleteQuietly(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException | IllegalArgumentException ignored) {
            // best effort: a leftover orphan file is harmless and never served
        }
    }
}
