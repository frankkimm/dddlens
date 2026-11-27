package de.kimmlingen.dddlens.domain.diff;

import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Kind of change for which a comparison counts as failed, e.g. to stop a build when a pull request adds a type
 * without role. Each condition counts the changes that meet it; a condition is met if the count is above zero.
 */
public enum DiffCondition {

    /** A new finding about a type in scope without role. */
    NEW_UNASSIGNED("new-unassigned"),

    /** Any new finding. */
    NEW_FINDINGS("new-findings"),

    /** A new finding of severity error. */
    NEW_ERRORS("new-errors"),

    /** A type changed its role. */
    ROLE_CHANGED("role-changed"),

    /** A type was removed. */
    REMOVED_TYPE("removed-type"),

    /** A connection between two participants of the system was added. */
    NEW_SYSTEM_RELATION("new-system-relation"),

    /** Any change. */
    ANY("any");

    private final String text;

    DiffCondition(final String text) {
        this.text = text;
    }

    /**
     * Returns the name used on the command line and in reports.
     *
     * @return the name, e.g. {@code new-unassigned}
     */
    public String text() {
        return text;
    }

    /**
     * Parses the name of a condition.
     *
     * @param value the name, e.g. {@code role-changed}; case and surrounding blanks do not matter
     * @return the condition
     * @throws IllegalArgumentException if the name is unknown; the message names the allowed ones
     */
    public static DiffCondition parse(final String value) {
        final String normalised = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(condition -> condition.text.equals(normalised)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("unknown condition '" + value + "'; allowed: "
                + allowed()));
    }

    /**
     * Lists the names of all conditions.
     *
     * @return the names, separated by comma
     */
    public static String allowed() {
        return Arrays.stream(values()).map(DiffCondition::text).collect(Collectors.joining(", "));
    }

    /**
     * Counts the changes that meet the condition.
     *
     * @param diffs  comparisons of applications; may be empty
     * @param system comparison of the system overview; {@code null} if none was compared
     * @return the number of changes meeting the condition
     */
    public int count(final Collection<ModelDiff> diffs, final SystemDiff system) {
        if (this == NEW_SYSTEM_RELATION) {
            return system == null ? 0 : system.addedRelations();
        }
        int count = 0;
        for (final ModelDiff diff : diffs) {
            final DiffSummary summary = diff.summary();
            count += switch (this) {
                case NEW_UNASSIGNED -> summary.newUnassigned();
                case NEW_FINDINGS -> summary.findingsNew();
                case NEW_ERRORS -> summary.newErrors();
                case ROLE_CHANGED -> summary.rolesChanged();
                case REMOVED_TYPE -> summary.typesRemoved();
                case ANY -> summary.total();
                case NEW_SYSTEM_RELATION -> 0;
            };
        }
        return this == ANY && system != null ? count + system.total() : count;
    }
}
