package de.kimmlingen.dddlens.domain.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Key figures of the code of an application, collected while reading the source folders of its analysed modules:
 * main code without tests and without code generated into the build folder. Together with the number of types they
 * show at a glance how large and how complex a service is.
 *
 * @param files   source files
 * @param lines   lines with content; blank lines do not count
 * @param largest the largest source files by lines, largest first, at most {@link #LARGEST}
 */
public record CodeFacts(int files, long lines, List<SourceFile> largest) {

    /** How many of the largest source files are kept. */
    public static final int LARGEST = 5;

    /** No code read. */
    public static final CodeFacts EMPTY = new CodeFacts(0, 0, List.of());

    /**
     * Checks the values and keeps the largest files in order.
     *
     * @param files   not negative
     * @param lines   not negative
     * @param largest files; {@code null} becomes empty; more than {@link #LARGEST} are cut
     */
    public CodeFacts {
        if (files < 0 || lines < 0) {
            throw new IllegalArgumentException("files and lines must not be negative");
        }
        largest = largest == null ? List.of() : largest.stream().sorted(SourceFile.LARGEST_FIRST).limit(LARGEST)
            .toList();
    }

    /**
     * The figures of one source file.
     *
     * @param file the source file
     * @return the figures
     */
    public static CodeFacts of(final SourceFile file) {
        return new CodeFacts(1, file.lines(), List.of(file));
    }

    /**
     * Adds the figures of two parts of the code.
     *
     * @param other the other part
     * @return the sum, with the largest files of both
     */
    public CodeFacts plus(final CodeFacts other) {
        final List<SourceFile> both = new ArrayList<>(largest);
        both.addAll(other.largest);
        return new CodeFacts(files + other.files, lines + other.lines, both);
    }

    /**
     * A source file with its lines.
     *
     * @param type  the type it declares, as qualified name taken from its path below the source folder
     * @param lines lines with content
     */
    public record SourceFile(String type, long lines) {

        /** Larger files first, then by name. */
        static final Comparator<SourceFile> LARGEST_FIRST = Comparator.comparingLong(SourceFile::lines).reversed()
            .thenComparing(SourceFile::type);

        /**
         * Checks the values.
         *
         * @param type  required
         * @param lines not negative
         */
        public SourceFile {
            Objects.requireNonNull(type, "type");
            if (lines < 0) {
                throw new IllegalArgumentException("lines must not be negative");
            }
        }
    }
}
