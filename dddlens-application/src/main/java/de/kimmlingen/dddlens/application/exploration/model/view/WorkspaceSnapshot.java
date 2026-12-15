package de.kimmlingen.dddlens.application.exploration.model.view;

import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import de.kimmlingen.dddlens.domain.workspace.SystemRunRecord;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The outputs of the last runs of a workspace as read from disk: per application its model export and how its last
 * run ended, and the system overview. The views of the web UI are made from it.
 *
 * @param workspace    the workspace
 * @param applications the applications in the order of the workspace file, by name
 * @param system       the system overview; {@code null} if there is none
 * @param stamps       times of the files read, to notice changes
 * @param systemRun    how the system overview of the last run of all applications ended; {@code null} if unknown
 */
public record WorkspaceSnapshot(Workspace workspace, Map<String, LoadedApplication> applications,
        ExportedSystem system, Map<Path, Instant> stamps, SystemRunRecord systemRun) {

    /**
     * Validates and copies the components.
     *
     * @param workspace    not {@code null}
     * @param applications applications; copied in their order
     * @param system       system or {@code null}
     * @param stamps       stamps; copied
     * @param systemRun    record of the last overview or {@code null}
     */
    public WorkspaceSnapshot {
        Objects.requireNonNull(workspace, "workspace");
        applications = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(applications));
        stamps = Map.copyOf(stamps);
    }

    /**
     * Creates the snapshot without a record of the last system overview, e.g. of a recorded state.
     *
     * @param workspace    not {@code null}
     * @param applications applications; copied in their order
     * @param system       system or {@code null}
     * @param stamps       stamps; copied
     */
    public WorkspaceSnapshot(final Workspace workspace, final Map<String, LoadedApplication> applications,
            final ExportedSystem system, final Map<Path, Instant> stamps) {
        this(workspace, applications, system, stamps, null);
    }

    /**
     * Why the system overview is outdated: the last run of all applications could not make a new one, so that the
     * one shown is left by an earlier run.
     *
     * @return the cause of the failure; empty if the overview is current or nothing is known
     */
    public Optional<String> systemOutdated() {
        return systemRun == null || systemRun.successful() ? Optional.empty() : Optional.of(systemRun.message());
    }

    /**
     * Returns an application.
     *
     * @param name name
     * @return the application, empty if the workspace has none of this name
     */
    public Optional<LoadedApplication> application(final String name) {
        return Optional.ofNullable(applications.get(name));
    }

    /**
     * Returns the applications with a model export.
     *
     * @return the applications, in the order of the workspace file
     */
    public List<LoadedApplication> withModel() {
        return applications.values().stream().filter(application -> application.model() != null).toList();
    }

    /**
     * Name of the workspace for titles: the folder of its file.
     *
     * @return the name
     */
    public String name() {
        final Path directory = workspace.directory().toAbsolutePath().normalize();
        return directory.getFileName() == null ? directory.toString() : directory.getFileName().toString();
    }

    /**
     * One application with its outputs.
     *
     * @param application the application of the workspace file
     * @param model       its model export; {@code null} if there is none
     * @param exportFile  the file of the model export; {@code null} if there is none
     * @param exported    time of the model export; {@code null} if there is none
     * @param record      how its last run ended; {@code null} if it never ran
     * @param quick       {@code true} if the model export comes from a quick run after a correction, newer than the
     *                    one of the last full run
     * @param pending     {@code true} if its configuration differs from the last commit of the repository it lies in,
     *                    also when it was changed outside the views
     */
    public record LoadedApplication(Application application, ExportedModel model, Path exportFile, Instant exported,
            RunRecord record, boolean quick, boolean pending) {

        /**
         * Validates the components.
         *
         * @param application not {@code null}
         * @param model       model or {@code null}
         * @param exportFile  file or {@code null}
         * @param exported    time or {@code null}
         * @param record      record or {@code null}
         * @param quick       any
         * @param pending     any
         */
        public LoadedApplication {
            Objects.requireNonNull(application, "application");
        }

        /**
         * Creates an application without open changes of its configuration.
         *
         * @param application not {@code null}
         * @param model       model or {@code null}
         * @param exportFile  file or {@code null}
         * @param exported    time or {@code null}
         * @param record      record or {@code null}
         * @param quick       any
         */
        public LoadedApplication(final Application application, final ExportedModel model, final Path exportFile,
                final Instant exported, final RunRecord record, final boolean quick) {
            this(application, model, exportFile, exported, record, quick, false);
        }

        /**
         * Returns this application with the given state of its configuration.
         *
         * @param changed {@code true} if the configuration differs from its last commit
         * @return the application
         */
        public LoadedApplication withPending(final boolean changed) {
            return new LoadedApplication(application, model, exportFile, exported, record, quick, changed);
        }

        /**
         * Creates an application with the outputs of its last full run.
         *
         * @param application not {@code null}
         * @param model       model or {@code null}
         * @param exportFile  file or {@code null}
         * @param exported    time or {@code null}
         * @param record      record or {@code null}
         */
        public LoadedApplication(final Application application, final ExportedModel model, final Path exportFile,
                final Instant exported, final RunRecord record) {
            this(application, model, exportFile, exported, record, false);
        }

        /**
         * Returns the name.
         *
         * @return the name of the application
         */
        public String name() {
            return application.name();
        }
    }
}
