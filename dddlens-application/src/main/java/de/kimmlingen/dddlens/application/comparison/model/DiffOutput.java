package de.kimmlingen.dddlens.application.comparison.model;

import java.nio.file.Path;

/**
 * Where and how the result of a comparison is written.
 *
 * @param directory        directory for report and result; {@code null} if nothing is written
 * @param toStandardOutput {@code true} if the report goes to the standard output instead of files
 * @param language         language of the report, {@code en} or {@code de}
 * @param maxLength        maximum length of the report in characters; {@code 0} for no limit
 */
public record DiffOutput(Path directory, boolean toStandardOutput, String language, int maxLength) {

    /** Default maximum length; a comment of a pull request on common services holds 65 536 characters. */
    public static final int DEFAULT_MAX_LENGTH = 60_000;

    /** File name of the report. */
    public static final String REPORT_FILE = "architecture-diff.md";

    /** File name of the machine-readable result. */
    public static final String EXPORT_FILE = "architecture-diff.json";

    /**
     * Validates and normalises the components.
     *
     * @param directory        directory or {@code null}
     * @param toStandardOutput standard output
     * @param language         {@code de} for German, anything else becomes {@code en}
     * @param maxLength        not negative
     */
    public DiffOutput {
        language = "de".equalsIgnoreCase(language) ? "de" : "en";
        if (maxLength < 0) {
            throw new IllegalArgumentException("maximum length must not be negative: " + maxLength);
        }
    }

    /**
     * Returns the output of a comparison whose result is only returned, not written.
     *
     * @return English report with the default maximum length, nothing written
     */
    public static DiffOutput inMemory() {
        return new DiffOutput(null, false, "en", DEFAULT_MAX_LENGTH);
    }

    /**
     * Tells whether files are written.
     *
     * @return {@code true} with a directory and without standard output
     */
    public boolean writesFiles() {
        return directory != null && !toStandardOutput;
    }
}
