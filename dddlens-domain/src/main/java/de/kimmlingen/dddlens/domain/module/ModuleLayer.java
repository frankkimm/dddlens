package de.kimmlingen.dddlens.domain.module;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * The layer of a module.
 */
public enum ModuleLayer {

    /** Domain model. */
    DOMAIN(0, "domain"),
    /** Use cases, ports and application services. */
    APPLICATION(1, "application"),
    /** Inbound adapters, e.g. REST or messaging receivers. */
    INBOUND_ADAPTER(2, "inbound"),
    /** Outbound adapters, e.g. persistence or clients. */
    OUTBOUND_ADAPTER(2, "outbound"),
    /** Wiring and start of the application. */
    CONFIGURATION(3, "configuration"),
    /** Types of several layers without a clear majority; its dependencies are not checked. */
    MIXED(-1, "mixed"),
    /** No type with a role; its dependencies are not checked. */
    UNDETERMINED(-1, "undetermined");

    private final int level;

    private final String fileName;

    ModuleLayer(final int level, final String fileName) {
        this.level = level;
        this.fileName = fileName;
    }

    /**
     * Returns the level from the inside out: domain 0, application 1, adapters 2, configuration 3; -1 for a module
     * whose dependencies are not checked.
     *
     * @return the level
     */
    public int level() {
        return level;
    }

    /**
     * Tells whether the dependencies of a module of this layer are checked.
     *
     * @return {@code true} for domain, application, adapters and configuration
     */
    public boolean checked() {
        return level >= 0;
    }

    /**
     * Tells whether this is an adapter layer.
     *
     * @return {@code true} for inbound and outbound adapters
     */
    public boolean adapter() {
        return this == INBOUND_ADAPTER || this == OUTBOUND_ADAPTER;
    }

    /**
     * Returns the name in configurations, e.g. {@code inbound}.
     *
     * @return the name
     */
    public String fileName() {
        return fileName;
    }

    /**
     * Finds a layer by its name in configurations, ignoring case.
     *
     * @param name the name, e.g. {@code inbound}
     * @return the layer, empty if unknown
     */
    public static Optional<ModuleLayer> ofFileName(final String name) {
        final String wanted = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(layer -> layer.fileName.equals(wanted)).findFirst();
    }
}
