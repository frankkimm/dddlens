package de.kimmlingen.dddlens.application.rolemodel.model;

import java.util.Locale;
import java.util.Objects;

/**
 * A source file that was not compiled.
 *
 * @param path   path relative to the project directory, with {@code /}
 * @param reason why it was skipped
 */
public record SkippedFile(String path, Reason reason) {

    /**
     * Why a file was skipped.
     */
    public enum Reason {

        /** A language other than Java, e.g. Kotlin or Groovy. */
        OTHER_LANGUAGE,

        /** The file could not be parsed. */
        SYNTAX_ERROR;

        /**
         * Name in exports, e.g. {@code other-language}.
         *
         * @return lower-case name with hyphens
         */
        public String fileName() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    /**
     * Checks the components.
     *
     * @param path   relative path; must not be blank, {@code \} becomes {@code /}
     * @param reason reason; required
     */
    public SkippedFile {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("path must not be blank");
        }
        path = path.replace('\\', '/');
        Objects.requireNonNull(reason, "reason");
    }
}
