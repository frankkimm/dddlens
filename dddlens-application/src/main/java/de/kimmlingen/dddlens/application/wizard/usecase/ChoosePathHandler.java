package de.kimmlingen.dddlens.application.wizard.usecase;

import de.kimmlingen.dddlens.application.wizard.port.in.ChoosePathUseCase;
import de.kimmlingen.dddlens.application.wizard.port.out.PathDialogPort;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * Opens the dialog of the operating system at a sensible place: a given file starts in its folder, a missing path in
 * its nearest existing parent.
 */
public class ChoosePathHandler implements ChoosePathUseCase {

    private final PathDialogPort dialog;

    /**
     * Creates the handler.
     *
     * @param dialog the dialog of the operating system
     */
    public ChoosePathHandler(final PathDialogPort dialog) {
        this.dialog = Objects.requireNonNull(dialog, "dialog");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<Path> execute(final ChoosePathQuery query) {
        if (!dialog.available()) {
            return Optional.empty();
        }
        return dialog.choose(query.kind(), query.title(), folder(query.start()));
    }

    /** The nearest existing folder of a path, or {@code null}. */
    static Path folder(final Path start) {
        Path candidate = start == null ? null : start.toAbsolutePath().normalize();
        while (candidate != null && !Files.isDirectory(candidate)) {
            candidate = candidate.getParent();
        }
        return candidate;
    }
}
