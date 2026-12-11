package de.kimmlingen.dddlens.application.wizard.model;

import java.util.List;
import java.util.Objects;

/**
 * A frontend the wizard writes into the workspace, with paths relative to the workspace file.
 *
 * @param name      its name
 * @param directory its project folder
 * @param apis      the descriptions of the interfaces it calls
 * @param prefixes  which application serves which prefix; an entry without application is left out
 */
public record NewFrontend(String name, String directory, List<String> apis, List<Wizard.Prefix> prefixes) {

    /**
     * Validates and copies.
     *
     * @param name      not {@code null}
     * @param directory not {@code null}
     * @param apis      {@code null} becomes empty
     * @param prefixes  {@code null} becomes empty
     */
    public NewFrontend {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(directory, "directory");
        apis = apis == null ? List.of() : List.copyOf(apis);
        prefixes = prefixes == null ? List.of() : List.copyOf(prefixes);
    }
}
