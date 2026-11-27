package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.model.ApplicationFiles;
import de.kimmlingen.dddlens.application.port.in.ReadApplicationFileUseCase;
import de.kimmlingen.dddlens.application.service.ApplicationFilesService;
import java.util.Objects;

/**
 * Reads one of the listed files of an application.
 */
public class ReadApplicationFileHandler implements ReadApplicationFileUseCase {

    private final ApplicationFilesService files;

    /**
     * Creates the handler.
     *
     * @param files the files of applications
     */
    public ReadApplicationFileHandler(final ApplicationFilesService files) {
        this.files = Objects.requireNonNull(files, "files");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ApplicationFiles.Content execute(final ReadFileQuery query) {
        return files.read(query.workspaceFile(), query.application(), query.name());
    }
}
