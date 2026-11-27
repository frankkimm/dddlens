package de.kimmlingen.dddlens.domain.wizard;

import java.util.List;
import java.util.Objects;

/**
 * The values of a project the user confirms in the wizard, proposed from its facts and changeable.
 *
 * @param location     folder or Git URL
 * @param kind         how the types are got
 * @param name         name of the application in the workspace
 * @param version      version of the project; for a repository the branch, tag or commit to fetch
 * @param buildCommand command for a project that is built; {@code null} otherwise
 * @param analysed     modules analysed, as {@code groupId:artifactId}
 * @param classpath    further modules only for the class path
 * @param configPlace  where the {@code dddlens.yaml} lies
 * @param configFile   for {@link ConfigPlace#PROJECT} its path relative to the project; {@code null} otherwise
 */
public record ProjectDraft(String location, SourceKind kind, String name, String version, String buildCommand,
        List<String> analysed, List<String> classpath, ConfigPlace configPlace, String configFile) {

    /**
     * Validates and copies the components.
     *
     * @param location     not blank
     * @param kind         not {@code null}
     * @param name         any; checked by {@link WizardPolicy#check}
     * @param version      any
     * @param buildCommand blank becomes {@code null}
     * @param analysed     {@code null} becomes empty
     * @param classpath    {@code null} becomes empty
     * @param configPlace  {@code null} becomes {@link ConfigPlace#DOCUMENTATION}
     * @param configFile   blank becomes {@code null}
     */
    public ProjectDraft {
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("location must not be blank");
        }
        Objects.requireNonNull(kind, "kind");
        buildCommand = buildCommand == null || buildCommand.isBlank() ? null : buildCommand.strip();
        analysed = analysed == null ? List.of() : List.copyOf(analysed);
        classpath = classpath == null ? List.of() : List.copyOf(classpath);
        configPlace = configPlace == null ? ConfigPlace.DOCUMENTATION : configPlace;
        configFile = configFile == null || configFile.isBlank() ? null : configFile.strip();
    }
}
