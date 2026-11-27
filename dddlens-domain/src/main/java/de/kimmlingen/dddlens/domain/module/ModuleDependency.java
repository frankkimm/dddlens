package de.kimmlingen.dddlens.domain.module;

import java.util.Objects;

/**
 * A dependency of one module of the application on another.
 *
 * @param from       the depending module
 * @param to         the module depended on
 * @param scope      Maven scope
 * @param assessment the result of the check of its direction
 */
public record ModuleDependency(String from, String to, String scope, Assessment assessment)
        implements Comparable<ModuleDependency> {

    /**
     * The result of the check of the direction of a dependency.
     */
    public enum Assessment {

        /** Points inwards or to the same level. */
        OK,
        /** Points outwards, e.g. from the domain to an adapter. */
        OUTWARD,
        /** Connects two adapter modules. */
        ADAPTERS_COUPLED,
        /** Not checked: one of the modules has no checked layer or was not analysed. */
        NOT_ASSESSED
    }

    /**
     * Validates the components.
     *
     * @param from       module; required
     * @param to         module; required
     * @param scope      scope; {@code null} becomes {@code compile}
     * @param assessment assessment; {@code null} becomes {@link Assessment#NOT_ASSESSED}
     */
    public ModuleDependency {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        scope = scope == null ? "compile" : scope;
        assessment = assessment == null ? Assessment.NOT_ASSESSED : assessment;
    }

    /**
     * Returns this dependency with an assessment.
     *
     * @param result the assessment
     * @return the dependency
     */
    public ModuleDependency assessed(final Assessment result) {
        return new ModuleDependency(from, to, scope, result);
    }

    @Override
    public int compareTo(final ModuleDependency other) {
        final int byFrom = from.compareTo(other.from);
        return byFrom != 0 ? byFrom : to.compareTo(other.to);
    }
}
