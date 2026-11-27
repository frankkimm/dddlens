package de.kimmlingen.dddlens.adapter.out.bytecode;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import net.bytebuddy.dynamic.ClassFileLocator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("IndexedClassLocator")
class IndexedClassLocatorTest {

    @TempDir
    private Path dir;

    @Test
    @DisplayName("finds classes in directories and archives in the order of the entries")
    void shouldLocateInOrder() throws IOException {
        final Path classes = dir.resolve("classes");
        Files.createDirectories(classes.resolve("com/example"));
        Files.write(classes.resolve("com/example/Order.class"), new byte[] {1});
        final Path first = archive("first.jar", "com/example/Order.class", (byte) 2, "com/example/Line.class",
            (byte) 3);
        final Path second = archive("second.jar", "com/example/Line.class", (byte) 4);

        try (ClassFileLocator locator = new IndexedClassLocator(List.of(classes, first, second,
            dir.resolve("missing.jar")))) {
            assertThat(locator.locate("com.example.Order").resolve()).containsExactly(1);
            assertThat(locator.locate("com.example.Line").resolve()).containsExactly(3);
            assertThat(locator.locate("com.example.Unknown").isResolved()).isFalse();
        }
    }

    @Test
    @DisplayName("reads changed archives and class files again and keeps nothing open after closing")
    void shouldReadChangedFilesAgain() throws IOException {
        final Path classes = dir.resolve("classes");
        Files.createDirectories(classes.resolve("com/example"));
        final Path order = Files.write(classes.resolve("com/example/Order.class"), new byte[] {1});
        final Path jar = archive("lib.jar", "com/example/Line.class", (byte) 2);
        try (ClassFileLocator locator = new IndexedClassLocator(List.of(classes, jar))) {
            assertThat(locator.locate("com.example.Order").resolve()).containsExactly(1);
            assertThat(locator.locate("com.example.Line").resolve()).containsExactly(2);
        }

        // closed: the archive can be replaced, e.g. by a build
        Files.delete(jar);
        archive("lib.jar", "com/example/Other.class", (byte) 5);
        Files.setLastModifiedTime(jar, FileTime.fromMillis(Files.getLastModifiedTime(jar).toMillis() + 2000));
        Files.write(order, new byte[] {7, 8});
        Files.setLastModifiedTime(order, FileTime.fromMillis(Files.getLastModifiedTime(order).toMillis() + 2000));

        try (ClassFileLocator locator = new IndexedClassLocator(List.of(classes, jar))) {
            assertThat(locator.locate("com.example.Order").resolve()).containsExactly(7, 8);
            assertThat(locator.locate("com.example.Line").isResolved()).isFalse();
            assertThat(locator.locate("com.example.Other").resolve()).containsExactly(5);
        }
        assertThat(IndexedClassLocator.index(dir.resolve("none.jar"))).isEmpty();
    }

    private Path archive(final String name, final Object... entries) throws IOException {
        final Path file = dir.resolve(name);
        try (OutputStream out = Files.newOutputStream(file); JarOutputStream jar = new JarOutputStream(out)) {
            for (int i = 0; i < entries.length; i += 2) {
                jar.putNextEntry(new JarEntry((String) entries[i]));
                jar.write(new byte[] {(Byte) entries[i + 1]});
                jar.closeEntry();
            }
        }
        return file;
    }
}
