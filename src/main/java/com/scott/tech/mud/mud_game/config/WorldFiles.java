package com.scott.tech.mud.mud_game.config;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * One content directory per server process. External worlds are complete replacements.
 * Never add a world directory to the JVM class path or resolve its assets as URLs.
 */
public final class WorldFiles {
    private WorldFiles() {}

    public static Resource resource(String name) throws IOException {
        String directory = System.getProperty("mud.world.dir", System.getenv("MUD_WORLD_DIR"));
        if (!name.startsWith("world/") || name.contains("..")) {
            throw new IOException("Expected an asset inside world/: " + name);
        }
        if (directory == null || directory.isBlank()) {
            return new ClassPathResource(Objects.requireNonNull(name));
        }
        Path root = Path.of(directory).toRealPath();
        Path path = root.resolve(name.substring("world/".length())).normalize();
        if (!path.startsWith(root) || (Files.exists(path) && !path.toRealPath().startsWith(root))) {
            throw new IOException("Asset outside the world directory: " + name);
        }
        return new FileSystemResource(Objects.requireNonNull(path));
    }

    public static InputStream open(String name) throws IOException {
        return resource(name).getInputStream();
    }

    /** Retain live preview of source assets when running the bundled world in development. */
    static InputStream openUiAsset(Path resourcesRoot, String name) throws IOException {
        Resource resource = resource(name);
        if (resource instanceof ClassPathResource) {
            Path root = resourcesRoot.toAbsolutePath().normalize();
            Path path = root.resolve(name).normalize();
            if (!path.startsWith(root)) throw new IOException("Asset outside resources: " + name);
            if (Files.isRegularFile(path)) return Files.newInputStream(path);
        }
        return resource.getInputStream();
    }
}
