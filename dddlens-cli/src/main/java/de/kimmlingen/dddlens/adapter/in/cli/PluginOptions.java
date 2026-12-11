package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionOrigin;
import de.kimmlingen.dddlens.application.rolemodel.model.PluginSettings;
import java.util.LinkedHashSet;
import java.util.List;
import picocli.CommandLine.Option;

/**
 * Options of the commands that analyse code: further extensions to load and extensions to switch off. They add to the
 * section {@code plugins} of the workspace file.
 */
public class PluginOptions {

    @Option(names = "--plugin", paramLabel = "<coordinate|jar>",
        description = "Load an extension: Maven coordinate groupId:artifactId:version or a jar; may be repeated.")
    private List<String> plugins;

    @Option(names = "--disable-plugin", paramLabel = "<id>",
        description = "Switch an extension off by its identifier, e.g. java-kafka; may be repeated.")
    private List<String> disabled;

    /**
     * Creates the options; picocli fills them.
     */
    public PluginOptions() {
        // filled by picocli
    }

    /**
     * Returns the extensions named on the command line.
     *
     * @return the settings
     */
    public PluginSettings settings() {
        return new PluginSettings(plugins == null ? null : plugins.stream()
            .map(plugin -> new PluginSettings.Plugin(plugin, null, ExtensionOrigin.COMMAND_LINE)).toList(),
            disabled == null ? null : new LinkedHashSet<>(disabled));
    }
}
