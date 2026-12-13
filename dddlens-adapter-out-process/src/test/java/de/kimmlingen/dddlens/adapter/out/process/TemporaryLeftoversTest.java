package de.kimmlingen.dddlens.adapter.out.process;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TemporaryLeftovers")
class TemporaryLeftoversTest {

    @TempDir
    private Path folder;

    @Test
    @DisplayName("removes old leftovers of dddlens and keeps fresh ones and those of others")
    void shouldRemoveOldLeftovers() throws IOException {
        final Instant now = Instant.parse("2026-12-12T12:00:00Z");
        final Path old = Files.createDirectories(folder.resolve("dddlens-sources-1/classes"));
        Files.writeString(old.resolve("A.class"), "x");
        final Path log = Files.writeString(folder.resolve("dddlens-renderer-2.log"), "log");
        final Path fresh = Files.createDirectory(folder.resolve("dddlens-renderer-3"));
        final Path other = Files.createDirectory(folder.resolve("other-4"));
        for (final Path entry : new Path[] {old, old.getParent(), log, other}) {
            Files.setLastModifiedTime(entry, FileTime.from(now.minus(Duration.ofDays(2))));
        }
        Files.setLastModifiedTime(fresh, FileTime.from(now.minus(Duration.ofHours(1))));

        assertThat(TemporaryLeftovers.clean(folder, now, TemporaryLeftovers.AGE)).isEqualTo(2);

        assertThat(folder.resolve("dddlens-sources-1")).doesNotExist();
        assertThat(log).doesNotExist();
        assertThat(fresh).exists();
        assertThat(other).exists();
        assertThat(TemporaryLeftovers.clean(folder.resolve("missing"), now, TemporaryLeftovers.AGE)).isZero();

        // below the central folder only one process of dddlens writes: what it finds at its start is left over
        assertThat(TemporaryLeftovers.clean(folder, now, Duration.ZERO)).isOne();
        assertThat(fresh).doesNotExist();
    }
}
