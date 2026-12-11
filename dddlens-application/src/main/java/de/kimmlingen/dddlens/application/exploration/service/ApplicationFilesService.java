package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.ApplicationFiles;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The files of an application to look at: configuration, workspace file and the reports and JSON outputs in its output
 * directory.
 * A file is read only by a name of the list, never by a path from outside.
 */
public class ApplicationFilesService {

    /** Name of the configuration in the list. */
    public static final String CONFIGURATION = "configuration";

    /** Name of the workspace file in the list. */
    public static final String WORKSPACE = "workspace";

    private static final String JSON = ".json";

    private static final String MARKDOWN = ".md";

    private final WorkspacePreparationService preparation;

    private final TextFilePort files;

    /**
     * Creates the service.
     *
     * @param preparation loading of the workspace
     * @param files       reading files
     */
    public ApplicationFilesService(final WorkspacePreparationService preparation, final TextFilePort files) {
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.files = Objects.requireNonNull(files, "files");
    }

    /**
     * Lists the files of an application.
     *
     * @param workspaceFile the workspace file
     * @param application   name of the application
     * @return the files, configuration first
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} for an unknown application
     */
    public ApplicationFiles list(final Path workspaceFile, final String application) {
        final Workspace workspace = preparation.load(workspaceFile);
        final Application found = workspace.applications().stream()
            .filter(candidate -> candidate.name().equals(application)).findFirst()
            .orElseThrow(() -> new DddlensException(DddlensException.INVALID_INPUT, "Unknown application '"
                + application + "' in " + workspaceFile));
        final List<ApplicationFiles.File> listed = new ArrayList<>();
        listed.add(file(CONFIGURATION, ApplicationFiles.Kind.CONFIGURATION, found.configFile()));
        listed.add(file(WORKSPACE, ApplicationFiles.Kind.WORKSPACE, workspace.file().toAbsolutePath().normalize()));
        for (final String ending : List.of(MARKDOWN, JSON)) {
            for (final Path output : files.files(found.output().directory(), ending)) {
                listed.add(file(output.getFileName().toString(), ApplicationFiles.Kind.OUTPUT, output));
            }
        }
        return new ApplicationFiles(found.name(), listed);
    }

    /**
     * Reads one of the listed files.
     *
     * @param workspaceFile the workspace file
     * @param application   name of the application
     * @param name          name of the file as listed
     * @return the file with its content
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for a name that is not listed or a
     *         missing file
     */
    public ApplicationFiles.Content read(final Path workspaceFile, final String application, final String name) {
        final ApplicationFiles.File file = list(workspaceFile, application).files().stream()
            .filter(candidate -> candidate.name().equals(name)).findFirst()
            .orElseThrow(() -> new DddlensException(DddlensException.UNKNOWN_REFERENCE, "No file '" + name
                + "' of " + application));
        final String content = files.read(file.path()).orElseThrow(() -> new DddlensException(
            DddlensException.UNKNOWN_REFERENCE, "The file " + file.path() + " does not exist; run " + application
                + " first"));
        return new ApplicationFiles.Content(file, content);
    }

    private ApplicationFiles.File file(final String name, final ApplicationFiles.Kind kind, final Path path) {
        return new ApplicationFiles.File(name, kind, path, files.size(path), files.modified(path).orElse(null));
    }
}
