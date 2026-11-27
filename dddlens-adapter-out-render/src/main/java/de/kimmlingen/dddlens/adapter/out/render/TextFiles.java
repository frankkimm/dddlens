package de.kimmlingen.dddlens.adapter.out.render;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes text files only when their content changes, so that an unchanged output keeps its file: Git sees no change,
 * also where it checked the file out with other line endings.
 */
public final class TextFiles {

    private TextFiles() {
    }

    /**
     * Writes a text file in UTF-8 unless it already holds the same text; line endings do not count as a change.
     *
     * @param file    the file
     * @param content the text
     * @return {@code true} if the file was written
     * @throws IOException if the file cannot be read or written
     */
    public static boolean write(final Path file, final String content) throws IOException {
        if (Files.isRegularFile(file) && same(Files.readString(file, StandardCharsets.UTF_8), content)) {
            return false;
        }
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return true;
    }

    private static boolean same(final String existing, final String content) {
        return existing.replace("\r\n", "\n").equals(content.replace("\r\n", "\n"));
    }
}
