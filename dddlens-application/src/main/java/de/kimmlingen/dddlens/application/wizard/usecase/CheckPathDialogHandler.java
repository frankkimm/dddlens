package de.kimmlingen.dddlens.application.wizard.usecase;

import de.kimmlingen.dddlens.application.wizard.port.in.CheckPathDialogUseCase;
import de.kimmlingen.dddlens.application.wizard.port.out.PathDialogPort;
import java.util.Objects;

/**
 * Asks the dialog of the operating system whether it can be shown.
 */
public class CheckPathDialogHandler implements CheckPathDialogUseCase {

    private final PathDialogPort dialog;

    /**
     * Creates the handler.
     *
     * @param dialog the dialog of the operating system
     */
    public CheckPathDialogHandler(final PathDialogPort dialog) {
        this.dialog = Objects.requireNonNull(dialog, "dialog");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public boolean execute() {
        return dialog.available();
    }
}
