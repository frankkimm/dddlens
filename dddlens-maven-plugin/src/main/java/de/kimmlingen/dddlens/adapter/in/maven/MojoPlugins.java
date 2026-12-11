package de.kimmlingen.dddlens.adapter.in.maven;

import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionOrigin;
import de.kimmlingen.dddlens.application.rolemodel.model.PluginSettings;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.maven.artifact.Artifact;
import org.apache.maven.model.Dependency;
import org.apache.maven.plugin.descriptor.PluginDescriptor;

/**
 * The extensions of a goal: the {@code <dependencies>} of the plugin in the POM of the project are on the class path
 * of the plugin already; the goal names them so that reports show their origin, and passes the switched off ones.
 */
final class MojoPlugins {

    private MojoPlugins() {
    }

    /**
     * Returns the extensions of the goal.
     *
     * @param plugin   the descriptor of the running plugin; {@code null} outside Maven, e.g. in tests
     * @param disabled identifiers of extensions to switch off; {@code null} for none
     * @return the settings
     */
    static PluginSettings settings(final PluginDescriptor plugin, final List<String> disabled) {
        final List<PluginSettings.Plugin> load = new ArrayList<>();
        if (plugin != null && plugin.getPlugin() != null && plugin.getArtifacts() != null) {
            final Set<String> declared = new LinkedHashSet<>();
            for (final Dependency dependency : plugin.getPlugin().getDependencies()) {
                declared.add(dependency.getGroupId() + ":" + dependency.getArtifactId());
            }
            for (final Artifact artifact : plugin.getArtifacts()) {
                final File file = artifact.getFile();
                if (file != null && declared.contains(artifact.getGroupId() + ":" + artifact.getArtifactId())) {
                    load.add(new PluginSettings.Plugin(file.getAbsolutePath(), null, ExtensionOrigin.MAVEN_PLUGIN));
                }
            }
        }
        return new PluginSettings(load, disabled == null ? null : new LinkedHashSet<>(disabled));
    }
}
