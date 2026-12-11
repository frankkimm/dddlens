package de.kimmlingen.dddlens.adapter.in.cli;

import java.nio.file.Path;

/**
 * A command whose run depends on the extensions: it names those of the command line and its workspace file.
 */
interface UsesPlugins {

    /**
     * Returns the extensions named on the command line.
     *
     * @return the options
     */
    PluginOptions pluginOptions();

    /**
     * Returns the workspace file whose section {@code plugins} applies.
     *
     * @return the file; {@code null} without a workspace
     */
    Path pluginWorkspace();
}
