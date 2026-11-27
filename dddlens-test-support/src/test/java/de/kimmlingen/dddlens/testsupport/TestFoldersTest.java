package de.kimmlingen.dddlens.testsupport;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TestFolders")
class TestFoldersTest {

    @TempDir
    private Path temp;

    @Test
    @DisplayName("removes a folder with read-only files as Git writes them")
    void shouldRemoveReadOnlyFiles() throws IOException {
        final Path folder = Files.createDirectories(temp.resolve("repo/.git/objects/ab"));
        final Path object = Files.writeString(folder.resolve("cdef"), "blob");
        assertThat(object.toFile().setReadOnly()).isTrue();

        assertThat(TestFolders.deleteQuietly(temp.resolve("repo"))).isTrue();

        assertThat(temp.resolve("repo")).doesNotExist();
    }

    @Test
    @DisplayName("waits until a file held for a moment is free and removes it then")
    void shouldRemoveFileHeldForAMoment() throws Exception {
        final Path folder = Files.createDirectories(temp.resolve("build"));
        final Path log = Files.writeString(folder.resolve("build.log"), "line");
        final FileChannel channel = FileChannel.open(log, StandardOpenOption.WRITE);
        final var lock = channel.lock();
        final CompletableFuture<Void> release = CompletableFuture.runAsync(() -> {
            try {
                lock.release();
                channel.close();
            } catch (final IOException e) {
                throw new IllegalStateException(e);
            }
        }, CompletableFuture.delayedExecutor(300, TimeUnit.MILLISECONDS));

        final boolean removed = TestFolders.deleteQuietly(folder);
        release.join();

        assertThat(removed).isTrue();
        assertThat(folder).doesNotExist();
    }

    @Test
    @DisplayName("does nothing for a folder that does not exist")
    void shouldIgnoreMissingFolder() {
        final Path missing = temp.resolve("missing");

        TestFolders.makeWritable(missing);

        assertThat(TestFolders.deleteQuietly(missing)).isTrue();
    }
}
