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
 * @param demand  modules of dddlens the workspace needs, by artifact, loaded in the version of dddlens
 */
public record PluginSettings(List<Plugin> load, Set<String> disable, Set<String> demand) {

    /** Only the extensions shipped with dddlens, all switched on. */
    public static final PluginSettings NONE = new PluginSettings(null, null, null);

    /**
     * Copies the lists.
     *
     * @param load    extensions to load; {@code null} for none
     * @param disable identifiers to switch off; {@code null} for none
     * @param demand  modules of dddlens to load; {@code null} for none
     */
    public PluginSettings {
        load = load == null ? List.of() : List.copyOf(load);
        disable = disable == null ? Set.of() : Set.copyOf(new LinkedHashSet<>(disable));
        demand = demand == null ? Set.of() : Set.copyOf(new LinkedHashSet<>(demand));
    }

    /**
     * Creates settings without modules the workspace needs.
     *
     * @param load    extensions to load; {@code null} for none
     * @param disable identifiers to switch off; {@code null} for none
     */
    public PluginSettings(final List<Plugin> load, final Set<String> disable) {
        this(load, disable, null);
    }

    /**
     * Returns the settings with a further module of dddlens the workspace needs.
     *
     * @param artifact the artifact of the module, e.g. {@code dddlens-deployment}
     * @return the settings
     */
    public PluginSettings demanding(final String artifact) {
        final Set<String> all = new LinkedHashSet<>(demand);
        all.add(Objects.requireNonNull(artifact, "artifact"));
        return new PluginSettings(load, disable, all);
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
        final Set<String> needed = new LinkedHashSet<>(demand);
        needed.addAll(further.demand());
        return new PluginSettings(plugins, off, needed);
    }

    /**
     * Tells whether the settings name nothing.
     *
     * @return {@code true} without plugins to load or switch off and without modules needed
     */
    public boolean isEmpty() {
        return load.isEmpty() && disable.isEmpty() && demand.isEmpty();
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
