package de.kimmlingen.dddlens.domain.workspace;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Where the facts about the classes of an application come from.
 */
public enum SourceSelection {

    /** Compiled classes if every analysed module has them, otherwise the sources of the project directory. */
    AUTO,

    /** Compiled classes only, as before. */
    CLASSES,

    /** Sources only; no build command runs. */
    SOURCES;

    /**
     * Name used in workspace files and on the command line.
     *
     * @return lower-case name
     */
    public String fileName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * Finds the selection with the given name of a workspace file or the command line.
     *
     * @param name name such as {@code sources}; case is ignored
     * @return the selection, empty for an unknown name
     */
    public static Optional<SourceSelection> ofFileName(final String name) {
        if (name == null) {
            return Optional.empty();
        }
        return Arrays.stream(values()).filter(value -> value.fileName().equalsIgnoreCase(name.strip()))
            .findFirst();
    }
}
