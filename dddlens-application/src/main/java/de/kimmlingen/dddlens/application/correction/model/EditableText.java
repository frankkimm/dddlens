package de.kimmlingen.dddlens.application.correction.model;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Objects;

/**
 * The content of a configuration file as read for a change, with what identifies this content.
 *
 * @param file        the file
 * @param text        its content
 * @param fingerprint hash of the content; a change is written only while the file still has it
 * @param modified    when the file was last changed
 */
public record EditableText(Path file, String text, String fingerprint, Instant modified) {

    /**
     * Checks the values.
     *
     * @param file        not {@code null}
     * @param text        not {@code null}
     * @param fingerprint not {@code null}
     * @param modified    any
     */
    public EditableText {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(fingerprint, "fingerprint");
    }
}
