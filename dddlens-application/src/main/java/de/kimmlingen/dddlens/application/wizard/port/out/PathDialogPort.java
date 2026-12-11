package de.kimmlingen.dddlens.application.wizard.port.out;

import de.kimmlingen.dddlens.application.wizard.model.PathKind;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Lets the person at the computer choose a folder or file in the dialog of the operating system, for a user interface
 * running in a browser, which may not learn paths itself.
 */
public interface PathDialogPort {

    /**
     * Tells whether a dialog can be shown, i.e. there is a screen and a program for the dialog.
     *
     * @return {@code true} if {@link #choose} can open a dialog
     */
    boolean available();

    /**
     * Opens the dialog and waits until it closes.
     *
     * @param kind  what may be chosen
     * @param title title of the dialog
     * @param start folder the dialog starts in; {@code null} for the default of the system
     * @return the chosen path; empty if the dialog was cancelled or cannot be shown
     */
    Optional<Path> choose(PathKind kind, String title, Path start);
}
