package de.kimmlingen.dddlens.domain.module;

import java.util.List;
import java.util.Objects;

/**
 * A Maven module of the application.
 *
 * @param name        its name, as the modules of the types are named, e.g. {@code order-domain}
 * @param coordinate  group and artifact, e.g. {@code com.example:order-domain}; {@code null} if unknown
 * @param analysed    whether its types were analysed
 * @param external    the libraries it depends on, sorted
 * @param layer       its layer; {@code null} until assigned
 * @param configured  whether the layer is set in the configuration instead of found from the roles
 * @param shares      the layers of its types with a role, largest first
 * @param group       the aggregating module it stands in within the project, e.g. {@code catalog-modules};
 *                    {@code null} if it stands directly below the aggregating module of the project
 */
public record ModuleInfo(String name, String coordinate, boolean analysed, List<ExternalDependency> external,
        ModuleLayer layer, boolean configured, List<LayerShare> shares, String group) {

    /**
     * Validates the name and copies the lists.
     *
     * @param name       name; required
     * @param coordinate coordinate or {@code null}
     * @param analysed   analysed or not
     * @param external   libraries or {@code null}
     * @param layer      layer or {@code null}
     * @param configured set in the configuration
     * @param shares     shares or {@code null}
     * @param group      aggregating module or {@code null}
     */
    public ModuleInfo {
        Objects.requireNonNull(name, "name");
        external = external == null ? List.of() : external.stream().sorted().toList();
        shares = shares == null ? List.of() : List.copyOf(shares);
    }

    /**
     * Creates a module that stands directly below the aggregating module of the project.
     *
     * @param name       name; required
     * @param coordinate coordinate or {@code null}
     * @param analysed   analysed or not
     * @param external   libraries or {@code null}
     * @param layer      layer or {@code null}
     * @param configured set in the configuration
     * @param shares     shares or {@code null}
     */
    public ModuleInfo(final String name, final String coordinate, final boolean analysed,
            final List<ExternalDependency> external, final ModuleLayer layer, final boolean configured,
            final List<LayerShare> shares) {
        this(name, coordinate, analysed, external, layer, configured, shares, null);
    }

    /**
     * Returns this module with its layer.
     *
     * @param assigned   the layer
     * @param fromConfig {@code true} if set in the configuration
     * @param found      the layers of its types
     * @return the module
     */
    public ModuleInfo withLayer(final ModuleLayer assigned, final boolean fromConfig, final List<LayerShare> found) {
        return new ModuleInfo(name, coordinate, analysed, external, assigned, fromConfig, found, group);
    }

    /**
     * Returns this module in an aggregating module.
     *
     * @param aggregating the aggregating module or {@code null}
     * @return the module
     */
    public ModuleInfo withGroup(final String aggregating) {
        return new ModuleInfo(name, coordinate, analysed, external, layer, configured, shares, aggregating);
    }

    /**
     * Returns the number of its types with a role.
     *
     * @return the number
     */
    public int typesWithRole() {
        return shares.stream().mapToInt(LayerShare::count).sum();
    }
}
