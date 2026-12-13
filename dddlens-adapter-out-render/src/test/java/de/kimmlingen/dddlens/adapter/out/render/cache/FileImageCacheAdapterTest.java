package de.kimmlingen.dddlens.adapter.out.render.cache;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("FileImageCacheAdapter")
class FileImageCacheAdapterTest {

    private static final String FIRST = "a".repeat(64);
    private static final String SECOND = "b".repeat(64);
    private static final String THIRD = "c".repeat(64);

    @TempDir
    private Path folder;

    @Test
    @DisplayName("keeps an image by its key and reads it back")
    void shouldKeepImages() {
        final FileImageCacheAdapter cache = new FileImageCacheAdapter(folder.resolve("bpmn"), 1_000);

        cache.write(FIRST, "<svg>1</svg>");

        assertThat(cache.read(FIRST)).contains("<svg>1</svg>");
        assertThat(cache.read(SECOND)).isEmpty();
        assertThat(cache.read("../escape")).isEmpty();
    }

    @Test
    @DisplayName("removes the images used longest ago when the folder grows above its limit")
    void shouldStayBelowTheLimit() throws IOException {
        final FileImageCacheAdapter cache = new FileImageCacheAdapter(folder, 25);
        cache.write(FIRST, "x".repeat(10));
        cache.write(SECOND, "y".repeat(10));
        Files.setLastModifiedTime(folder.resolve(FIRST + ".svg"), FileTime.from(Instant.parse("2026-01-01T00:00:00Z")));
        Files.setLastModifiedTime(folder.resolve(SECOND + ".svg"), FileTime.from(Instant.parse("2026-01-02T00:00:00Z")));
        cache.read(FIRST);

        cache.write(THIRD, "z".repeat(10));

        assertThat(cache.read(SECOND)).isEmpty();
        assertThat(cache.read(FIRST)).isPresent();
        assertThat(cache.read(THIRD)).isPresent();
    }
}
