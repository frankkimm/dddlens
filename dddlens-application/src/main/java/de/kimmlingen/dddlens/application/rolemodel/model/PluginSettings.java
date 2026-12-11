package de.kimmlingen.dddlens.application.rolemodel.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Which extensions a run loads in addition to those shipped with dddlens, and which it switches off.
 *
 * @param load    extensions to load, in the order named
 * @param disable identifiers of extensions to switch off, shipped or loaded
 */
public record PluginSettings(List<Plugin> load, Set<String> disable) {

    /** Only the extensions shipped with dddlens, all switched on. */
    public static final PluginSettings NONE = new PluginSettings(null, null);

    /**
     * Copies the lists.
     *
     * @param load    extensions to load; {@code null} for none
     * @param disable identifiers to switch off; {@code null} for none
     */
    public PluginSettings {
        load = load == null ? List.of() : List.copyOf(load);
        disable = disable == null ? Set.of() : Set.copyOf(new LinkedHashSet<>(disable));
    }

    /**
     * Adds further settings, e.g. those of the command line to those of the workspace file.
     *
     * @param further the further settings
     * @return both together
     */
    public PluginSettings and(final PluginSettings further) {
        final List<Plugin> plugins = new ArrayList<>(load);
        plugins.addAll(further.load());
        final Set<String> off = new LinkedHashSet<>(disable);
        off.addAll(further.disable());
        return new PluginSettings(plugins, off);
    }

    /**
     * Tells whether the settings name nothing.
     *
     * @return {@code true} without plugins to load or switch off
     */
    public boolean isEmpty() {
        return load.isEmpty() && disable.isEmpty();
    }

    /**
     * One extension to load.
     *
     * @param artifact   Maven coordinate {@code groupId:artifactId:version}, or the path of a jar
     * @param repository address of a further remote repository to resolve it from; {@code null} for the configured
     *                   ones
     * @param origin     where it was named
     */
    public record Plugin(String artifact, String repository, ExtensionOrigin origin) {

        /**
         * Checks the values.
         *
         * @param artifact   coordinate or path; not blank
         * @param repository further repository; {@code null} or blank for none
         * @param origin     where it was named; not {@code null}
         */
        public Plugin {
            Objects.requireNonNull(artifact, "artifact");
            Objects.requireNonNull(origin, "origin");
            if (artifact.isBlank()) {
                throw new IllegalArgumentException("a plugin needs a coordinate or a jar");
            }
            repository = repository == null || repository.isBlank() ? null : repository;
        }
    }
}
