package de.kimmlingen.dddlens.domain.module;

import java.util.Objects;

/**
 * What the check of the modules found.
 *
 * @param kind   the kind
 * @param module the module concerned
 * @param other  the other module or library; {@code null} if none
 */
public record ModuleViolation(Kind kind, String module, String other) implements Comparable<ModuleViolation> {

    /**
     * Kind of a finding of the check.
     */
    public enum Kind {

        /** A dependency points outwards. */
        OUTWARD,
        /** Two adapter modules depend on each other. */
        ADAPTERS_COUPLED,
        /** The domain module uses a framework. */
        FRAMEWORK_IN_DOMAIN,
        /** The name of a module suggests another layer than its types. */
        NAME_MISMATCH,
        /** The layer of a module cannot be told; its dependencies are not checked. */
        UNDETERMINED
    }

    /**
     * Validates the components.
     *
     * @param kind   kind; required
     * @param module module; required
     * @param other  other or {@code null}
     */
    public ModuleViolation {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(module, "module");
    }

    @Override
    public int compareTo(final ModuleViolation other) {
        final int byKind = kind.compareTo(other.kind);
        if (byKind != 0) {
            return byKind;
        }
        final int byModule = module.compareTo(other.module);
        return byModule != 0 ? byModule : String.valueOf(this.other).compareTo(String.valueOf(other.other));
    }
}
