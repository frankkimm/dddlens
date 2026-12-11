package de.kimmlingen.dddlens.application.wizard.port.in;

/**
 * Tells whether the dialog of the operating system for folders and files can be offered, i.e. the server has a screen
 * and a program for the dialog.
 */
public interface CheckPathDialogUseCase {

    /**
     * Tells whether the dialog can be offered.
     *
     * @return {@code false} without screen or program for the dialog
     */
    boolean execute();
}
