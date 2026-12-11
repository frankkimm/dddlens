package de.kimmlingen.dddlens.application.exploration.usecase;

import de.kimmlingen.dddlens.application.exploration.model.ApplicationFiles;
import de.kimmlingen.dddlens.application.exploration.port.in.LoadApplicationFilesUseCase;
import de.kimmlingen.dddlens.application.exploration.service.ApplicationFilesService;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Lists the files of an application to look at.
 */
public class LoadApplicationFilesHandler implements LoadApplicationFilesUseCase {

    private final ApplicationFilesService files;

    /**
     * Creates the handler.
     *
     * @param files the files of applications
     */
    public LoadApplicationFilesHandler(final ApplicationFilesService files) {
        this.files = Objects.requireNonNull(files, "files");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ApplicationFiles execute(final Path workspaceFile, final String application) {
        return files.list(workspaceFile, application);
    }
}
