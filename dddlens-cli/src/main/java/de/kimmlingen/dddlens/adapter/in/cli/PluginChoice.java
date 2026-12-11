package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.rolemodel.model.PluginSettings;
import java.nio.file.Path;

/**
 * The extensions of one call of the command line, known once the arguments are read and before the use cases are
 * wired: the workspace file whose section {@code plugins} applies and the options of the command line.
 */
public final class PluginChoice {

    private Path workspace;

    private PluginSettings commandLine = PluginSettings.NONE;

    /**
     * Creates an empty choice: only the extensions shipped with dddlens.
     */
    public PluginChoice() {
        // filled when the arguments are read
    }

    /**
     * Notes the choice of a command.
     *
     * @param file    workspace file; {@code null} without one
     * @param options extensions of the command line
     */
    void choose(final Path file, final PluginSettings options) {
        this.workspace = file;
        this.commandLine = options == null ? PluginSettings.NONE : options;
    }

    /**
     * Returns the workspace file whose section {@code plugins} applies.
     *
     * @return the file; {@code null} without one
     */
    public Path workspace() {
        return workspace;
    }

    /**
     * Returns the extensions of the command line.
     *
     * @return the settings
     */
    public PluginSettings commandLine() {
        return commandLine;
    }
}
