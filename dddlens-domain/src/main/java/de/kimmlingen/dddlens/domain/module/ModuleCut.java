package de.kimmlingen.dddlens.domain.module;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * How the modules of an application are cut: by subject, when at least two modules or aggregating modules hold a
 * subject each with types of domain, application and adapters, otherwise by layer.
 *
 * @param sliced   {@code true} if the application is cut by subject
 * @param subjects the modules or aggregating modules that hold a subject each, sorted by name; empty if not cut by
 *                 subject
 * @param shared   modules or aggregating modules without a subject of their own that at least two subjects depend on,
 *                 sorted by name; empty if not cut by subject
 */
public record ModuleCut(boolean sliced, List<Unit> subjects, List<Unit> shared) {

    /** Cut by layer, or no modules. */
    public static final ModuleCut NONE = new ModuleCut(false, null, null);

    /**
     * Sorts and copies the lists.
     *
     * @param sliced   cut by subject
     * @param subjects subjects or {@code null}
     * @param shared   shared units or {@code null}
     */
    public ModuleCut {
        subjects = subjects == null ? List.of() : subjects.stream().sorted(Comparator.comparing(Unit::name)).toList();
        shared = shared == null ? List.of() : shared.stream().sorted(Comparator.comparing(Unit::name)).toList();
    }

    /**
     * Tells whether a module belongs to a subject.
     *
     * @param module name of the module
     * @return {@code true} if it is a subject or stands in an aggregating module that is one
     */
    public boolean inSubject(final String module) {
        return subjects.stream().anyMatch(unit -> unit.modules().contains(module));
    }

    /**
     * A module, or an aggregating module with the modules below it, as one unit of the cut.
     *
     * @param name        name of the module or of the aggregating module
     * @param modules     the analysed modules of the unit, sorted
     * @param layers      the layers of their types with a role, inbound and outbound adapters as one, in the order of
     *                    the layers; for an aggregating module told by the names of its modules, those layers
     * @param aggregating {@code true} for an aggregating module
     * @param named       {@code true} if the names of the modules of an aggregating module tell its layers, as its
     *                    types with a role do not
     */
    public record Unit(String name, List<String> modules, List<ModuleLayer> layers, boolean aggregating,
            boolean named) {

        /**
         * Validates the name and copies the lists.
         *
         * @param name        name; required
         * @param modules     modules; {@code null} becomes empty
         * @param layers      layers; {@code null} becomes empty
         * @param aggregating aggregating module
         * @param named       layers told by the names
         */
        public Unit {
            Objects.requireNonNull(name, "name");
            modules = modules == null ? List.of() : modules.stream().sorted().toList();
            layers = layers == null ? List.of() : List.copyOf(layers);
        }

        /**
         * Creates a unit whose layers its types with a role tell.
         *
         * @param name        name; required
         * @param modules     modules; {@code null} becomes empty
         * @param layers      layers; {@code null} becomes empty
         * @param aggregating aggregating module
         */
        public Unit(final String name, final List<String> modules, final List<ModuleLayer> layers,
                final boolean aggregating) {
            this(name, modules, layers, aggregating, false);
        }
    }
}
